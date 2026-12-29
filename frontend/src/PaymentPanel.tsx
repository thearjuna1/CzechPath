import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { apiRequest, useAuth } from './auth'
import { useLanguage } from './i18n'

type Option = { region: string; displayAmount: string; provider: string; available: boolean }
type Order = { id: number; status: string; currency: string; amountMinor: number }
type Checkout = { provider: string; url: string | null; publicKey: string | null; providerOrderId: string; amountMinor: number; currency: string }

declare global {
  interface Window {
    Razorpay?: new (options: Record<string, unknown>) => { open: () => void }
  }
}

function loadRazorpay() {
  if (window.Razorpay) return Promise.resolve()
  return new Promise<void>((resolve, reject) => {
    const script = document.createElement('script')
    script.src = 'https://checkout.razorpay.com/v1/checkout.js'
    script.onload = () => resolve()
    script.onerror = () => { script.remove(); reject(new Error('The payment window could not be loaded.')) }
    document.body.appendChild(script)
  })
}

/** Starts a checkout. It never grants access: only the provider's signed webhook does that. */
export default function PaymentPanel() {
  const { account } = useAuth()
  const { t } = useLanguage()
  const [options, setOptions] = useState<Option[]>([])
  const [orders, setOrders] = useState<Order[]>([])
  const [busy, setBusy] = useState(false)
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const keys = useRef<Record<string, string>>({})

  useEffect(() => {
    apiRequest<Option[]>('/api/payments/options')
      .then((list) => setOptions(Array.isArray(list) ? list.filter((item) => item.available === true) : []))
      .catch(() => setOptions([]))
  }, [])

  const refresh = () => apiRequest<Order[]>('/api/payments/orders')
    .then((list) => setOrders(Array.isArray(list) ? list : []))
    .catch(() => {})

  useEffect(() => { if (account && options.length) void refresh() }, [account, options.length])

  async function buy(region: string) {
    setError('')
    setNotice('')
    setBusy(true)
    // One key per attempt, so a double click cannot create two orders.
    keys.current[region] ??= crypto.randomUUID()
    try {
      const checkout = await apiRequest<Checkout>('/api/payments/checkout', {
        method: 'POST', body: JSON.stringify({ region, idempotencyKey: keys.current[region] }),
      })
      if (checkout.url) {
        window.location.assign(checkout.url)
        return
      }
      await loadRazorpay()
      new window.Razorpay!({
        key: checkout.publicKey,
        order_id: checkout.providerOrderId,
        amount: checkout.amountMinor,
        currency: checkout.currency,
        name: 'CzechPath',
        prefill: { email: account?.email, name: account?.displayName },
        handler: () => {
          setNotice(t('Payment received by the provider. Access unlocks once it is confirmed.'))
          void refresh()
        },
      }).open()
    } catch (reason) {
      delete keys.current[region]
      setError(reason instanceof Error ? reason.message : t('Checkout could not be started.'))
    } finally {
      setBusy(false)
    }
  }

  if (!options.length) {
    return <p className="mt-5 text-xs leading-5 text-slate-500">{t('Checkout is not enabled yet. These are planned prices; no payment is taken and no learning access is granted here.')}</p>
  }

  return <section className="mt-5 text-sm">
    {new URLSearchParams(window.location.search).get('checkout') === 'return' && <p role="status" className="mb-3 font-bold">{t('Access unlocks once the provider confirms your payment.')}</p>}
    {!account ? <Link to="/register" className="button-primary inline-block">{t('Create an account to buy')}</Link> :
      <div className="flex flex-wrap gap-3">
        {options.map((option) => <button key={option.region} className="button-primary" disabled={busy} onClick={() => void buy(option.region)}>
          {t(option.region === 'IN' ? 'Buy from India' : 'Buy from another country')} · {option.displayAmount}
        </button>)}
      </div>}
    <p className="mt-3 text-xs text-slate-500">{t('One-time payment. Access unlocks only after the payment provider confirms it.')}</p>
    {notice && <p role="status" className="mt-3 font-bold">{notice}</p>}
    {error && <p role="alert" className="mt-3 text-rose-700 dark:text-rose-200">{error}</p>}
    {orders.length > 0 && <ul className="mt-3">
      {orders.map((order) => <li key={order.id}>#{order.id} · {(order.amountMinor / 100).toFixed(2)} {order.currency} · {order.status}</li>)}
    </ul>}
  </section>
}

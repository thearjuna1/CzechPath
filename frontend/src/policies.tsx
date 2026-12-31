/** Privacy, terms, refund and contact pages, filled with the operator's own details. */
import { useEffect, useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { useLanguage } from './i18n'

export const policyPaths = ['/privacy', '/terms', '/refunds', '/contact']

type Site = { operatorName: string; contactEmail: string; refundDays: number | null }

let cached: Promise<Site | null> | null = null

/** True while the operator offers every lesson free to signed-in learners. */
export function useAllFree() {
  const [free, setFree] = useState(false)
  useEffect(() => {
    let active = true
    fetch('/api/public/site')
      .then((response) => (response.ok ? response.json() as Promise<{ allLessonsFree?: boolean }> : null))
      .then((site) => { if (active) setFree(site?.allLessonsFree === true) })
      .catch(() => {})
    return () => { active = false }
  }, [])
  return free
}

function useSite() {
  const [site, setSite] = useState<Site | null>(null)
  useEffect(() => {
    let active = true
    cached ??= fetch('/api/public/site')
      .then((response) => (response.ok ? response.json() as Promise<Site> : null))
      .catch(() => null)
    void cached.then((value) => {
      if (!value) cached = null
      if (active) setSite(value?.operatorName && value.contactEmail ? value : null)
    })
    return () => { active = false }
  }, [])
  return site
}

const titles: Record<string, [string, string]> = {
  '/privacy': ['Privacy policy', 'गोपनीयता नीति'],
  '/terms': ['Terms of use', 'उपयोग की शर्तें'],
  '/refunds': ['Refunds and cancellation', 'धन-वापसी और रद्दीकरण'],
  '/contact': ['Contact', 'संपर्क'],
}

export function PolicyLinks() {
  const { language } = useLanguage()
  if (!useSite()) return null
  return <>{policyPaths.map((path) => <Link key={path} className="nav-link" to={path}>{titles[path][language === 'hi' ? 1 : 0]}</Link>)}</>
}

function sections(path: string, site: Site, hindi: boolean): [string, string][] {
  const { operatorName: name, contactEmail: email, refundDays: days } = site
  const tx = (english: string, hi: string) => (hindi ? hi : english)
  if (path === '/privacy') return [
    [tx('What is stored', 'क्या रखा जाता है'), tx('Your email, display name, a one-way hash of your password, your profile photo if you add one, settings, lesson and practice progress, and your tutor chats.', 'आपका ईमेल, नाम, पासवर्ड का एक-तरफ़ा हैश, प्रोफ़ाइल फ़ोटो (यदि जोड़ें), सेटिंग, पाठ और अभ्यास की प्रगति, और ट्यूटर से बातचीत।')],
    [tx('Voice and microphone', 'आवाज़ और माइक्रोफ़ोन'), tx('Recordings you make stay in your browser. Speech recognition is provided by your browser, which may send audio to its maker. We receive only the text you submit, and do not keep that text for voice practice.', 'आपकी रिकॉर्डिंग आपके ब्राउज़र में ही रहती है। बोली पहचान आपका ब्राउज़र करता है, जो ऑडियो अपने निर्माता को भेज सकता है। हमें केवल आपका भेजा हुआ पाठ मिलता है, और आवाज़ अभ्यास का वह पाठ हम नहीं रखते।')],
    [tx('AI tutor', 'AI ट्यूटर'), tx('Tutor messages are answered by a language model run for this site, and are stored so you can return to them. You can delete any chat. Do not put sensitive details in them.', 'ट्यूटर के उत्तर इस साइट के लिए चलाया गया भाषा मॉडल देता है, और बातचीत सहेजी जाती है ताकि आप लौट सकें। आप कोई भी बातचीत हटा सकते हैं। उनमें निजी संवेदनशील जानकारी न लिखें।')],
    [tx('Cookies', 'कुकी'), tx('Only cookies needed to keep you signed in and to protect forms. Your browser also remembers your theme and language. There is no advertising or tracking.', 'केवल वे कुकी जो साइन इन बनाए रखने और फ़ॉर्म की सुरक्षा के लिए ज़रूरी हैं। आपका ब्राउज़र थीम और भाषा भी याद रखता है। कोई विज्ञापन या ट्रैकिंग नहीं है।')],
    [tx('Others who process data', 'डेटा संभालने वाले अन्य'), tx('Razorpay or Dodo Payments handle payments; card details never reach this site. An email provider delivers account emails, and a hosting provider runs the servers.', 'भुगतान Razorpay या Dodo Payments करते हैं; कार्ड की जानकारी इस साइट तक नहीं आती। खाते के ईमेल एक ईमेल सेवा भेजती है और सर्वर होस्टिंग कंपनी चलाती है।')],
    [tx('Your choices', 'आपके विकल्प'), tx(`You can change your details or delete your account on your profile page. For a copy of your data or any question, write to ${email}.`, `आप प्रोफ़ाइल पेज पर अपनी जानकारी बदल या खाता हटा सकते हैं। अपने डेटा की प्रति या किसी प्रश्न के लिए ${email} पर लिखें।`)],
  ]
  if (path === '/terms') return [
    [tx('The service', 'सेवा'), tx(`${name} runs CzechPath, a language learning site. It does not award an official CEFR certificate, and completing a level does not guarantee an exam result.`, `${name} CzechPath चलाता है, जो भाषा सीखने की साइट है। यह कोई आधिकारिक CEFR प्रमाणपत्र नहीं देता, और स्तर पूरा करने से परीक्षा के परिणाम की गारंटी नहीं होती।`)],
    [tx('Your account', 'आपका खाता'), tx('Keep your password private. One account is for one person. We may suspend accounts that abuse the service or try to break its security.', 'अपना पासवर्ड गुप्त रखें। एक खाता एक व्यक्ति के लिए है। सेवा का दुरुपयोग या सुरक्षा तोड़ने की कोशिश करने वाले खाते निलंबित किए जा सकते हैं।')],
    [tx('Payment and access', 'भुगतान और पहुँच'), tx('Lifetime access is a one-time payment for as long as CzechPath is operated. It unlocks once the payment provider confirms the payment.', 'आजीवन पहुँच एक बार का भुगतान है, जब तक CzechPath चलता है। भुगतान सेवा की पुष्टि के बाद पहुँच खुलती है।')],
    [tx('AI tutor', 'AI ट्यूटर'), tx('The tutor is software and can be wrong. Check important wording with a reliable source.', 'ट्यूटर एक सॉफ़्टवेयर है और गलत हो सकता है। ज़रूरी वाक्य किसी भरोसेमंद स्रोत से जाँचें।')],
    [tx('Contact', 'संपर्क'), email],
  ]
  if (path === '/refunds') return [
    [tx('Refunds', 'धन-वापसी'), days === null
      ? tx(`To ask about a refund, write to ${email} with the email of your account.`, `धन-वापसी के लिए अपने खाते के ईमेल के साथ ${email} पर लिखें।`)
      : tx(`You can ask for a full refund within ${days} days of paying. Write to ${email} with the email of your account.`, `भुगतान के ${days} दिनों के भीतर पूरी धन-वापसी माँग सकते हैं। अपने खाते के ईमेल के साथ ${email} पर लिखें।`)],
    [tx('What happens', 'आगे क्या होता है'), tx('Refunds go back to the method you paid with. Lifetime access ends once the refund is processed. There is no subscription to cancel.', 'धन उसी माध्यम में लौटता है जिससे भुगतान किया था। धन-वापसी होने पर आजीवन पहुँच खत्म हो जाती है। रद्द करने के लिए कोई सदस्यता नहीं है।')],
  ]
  return [[name, email]]
}

export function PolicyPage() {
  const { language } = useLanguage()
  const { pathname } = useLocation()
  const site = useSite()
  const hindi = language === 'hi'
  return <main className="mx-auto max-w-3xl px-5 py-14 sm:px-8">
    <h1 className="text-3xl font-bold">{titles[pathname]?.[hindi ? 1 : 0]}</h1>
    {site ? sections(pathname, site, hindi).map(([heading, body]) => <section key={heading} className="mt-6">
      <h2 className="text-lg font-bold">{heading}</h2>
      <p className="mt-2 text-slate-600 dark:text-slate-300">{body}</p>
    </section>) : <p className="mt-6">{hindi ? 'इस साइट के संचालक ने अभी यह पेज प्रकाशित नहीं किया है।' : 'The operator of this site has not published this page yet.'}</p>}
  </main>
}

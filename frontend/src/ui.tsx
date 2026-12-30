import { useEffect, useRef } from 'react'
import { useLocation } from 'react-router-dom'

/** Pages where the background may drift. Study screens stay still so text is easy to read. */
const livelyPaths = ['/', '/pricing', '/login', '/register']

/** The night sky behind every page, plus the pointer light used by `.spotlight` surfaces. */
export function Backdrop() {
  const sky = useRef<HTMLDivElement>(null)
  const { pathname } = useLocation()

  useEffect(() => {
    const matches = (query: string) => window.matchMedia?.(query).matches ?? false
    if (!matches('(hover: hover) and (pointer: fine)') || matches('(prefers-reduced-motion: reduce)')) return
    let frame = 0
    let last: PointerEvent | null = null
    const paint = () => {
      frame = 0
      const node = sky.current
      if (!node || !last) return
      const { clientX: x, clientY: y } = last
      node.classList.add('has-pointer')
      node.style.setProperty('--lx', `${x}px`)
      node.style.setProperty('--ly', `${y}px`)
      node.style.setProperty('--px', String(x / window.innerWidth - 0.5))
      node.style.setProperty('--py', String(y / window.innerHeight - 0.5))
      const card = last.target instanceof Element ? last.target.closest<HTMLElement>('.spotlight') : null
      if (card) {
        const box = card.getBoundingClientRect()
        card.style.setProperty('--mx', `${x - box.left}px`)
        card.style.setProperty('--my', `${y - box.top}px`)
      }
    }
    const move = (event: PointerEvent) => {
      last = event
      if (!frame) frame = window.requestAnimationFrame(paint)
    }
    window.addEventListener('pointermove', move, { passive: true })
    return () => {
      window.removeEventListener('pointermove', move)
      window.cancelAnimationFrame(frame)
    }
  }, [])

  return <div ref={sky} aria-hidden="true" className={`sky ${livelyPaths.includes(pathname) ? 'is-lively' : ''}`}>
    <div className="sky-aurora" />
    <div className="sky-stars" />
    <div className="sky-light" />
  </div>
}

/** A circular progress meter. The text inside is supplied by the caller. */
export function Ring({ percent, label, children }: { percent: number; label: string; children: React.ReactNode }) {
  const value = Math.max(0, Math.min(100, Math.round(percent)))
  return <div role="progressbar" aria-label={label} aria-valuenow={value} aria-valuemin={0} aria-valuemax={100} className="relative grid h-32 w-32 shrink-0 place-items-center">
    <svg viewBox="0 0 120 120" className="absolute inset-0 -rotate-90" aria-hidden="true">
      <circle cx="60" cy="60" r="52" fill="none" strokeWidth="9" className="stroke-slate-200 dark:stroke-white/10" />
      <circle cx="60" cy="60" r="52" fill="none" strokeWidth="9" strokeLinecap="round" stroke="url(#ring-fill)"
        strokeDasharray={`${value * 3.267} 326.7`} opacity={value ? 1 : 0} />
      <defs><linearGradient id="ring-fill"><stop stopColor="#22d3ee" /><stop offset="1" stopColor="#8b5cf6" /></linearGradient></defs>
    </svg>
    <div className="text-center">{children}</div>
  </div>
}

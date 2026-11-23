import { useEffect, useRef, useState } from 'react'

const C_PATH = 'M345.68,77.22c-146-55-230,19-265,84-55,102.23-6,250,105,275,108.33,24.4,177-15,223-75'
const LEFT_EYE = 'M206.14,226.31l.08.17-1.82-4.3a5.27,5.27,0,0,1,.29,1.17l-.64-4.78a17.36,17.36,0,0,1-.14,4.26l.64-4.78c-.06.46-.13.93-.23,1.39a13.7,13.7,0,0,0-.32,7.18,13.39,13.39,0,0,0,2.14,6.69,20.06,20.06,0,0,0,10.76,8.27l4.78.64a17.91,17.91,0,0,0,9.09-2.45l3.64-2.82A18,18,0,0,0,239,229c.05-.28.1-.56.14-.84.35-2.23.7-4.48.88-6.74a16.76,16.76,0,0,0,0-2.35c-.07-1-.25-2-.38-2.91s-.2-1.94-.4-2.87a23.28,23.28,0,0,0-2.1-5.16,20.08,20.08,0,0,0-10.75-8.27,13.61,13.61,0,0,0-7.18-.32,13.32,13.32,0,0,0-6.69,2.13L209,204.5a18,18,0,0,0-4.63,7.94l-.64,4.78a17.92,17.92,0,0,0,2.46,9.09Z'
const RIGHT_EYE = 'M291.14,220.31l.08.17-1.82-4.3a5.27,5.27,0,0,1,.29,1.17l-.64-4.78a17.36,17.36,0,0,1-.14,4.26l.64-4.78c-.06.46-.13.93-.23,1.39a13.7,13.7,0,0,0-.32,7.18,13.39,13.39,0,0,0,2.14,6.69,20.06,20.06,0,0,0,10.76,8.27l4.78.64a17.91,17.91,0,0,0,9.09-2.45l3.64-2.82A18,18,0,0,0,324,223c0-.28.1-.56.14-.84.35-2.23.7-4.48.88-6.74a16.76,16.76,0,0,0,0-2.35c-.07-1-.25-2-.38-2.91s-.2-1.94-.4-2.87a23.28,23.28,0,0,0-2.1-5.16,17.32,17.32,0,0,0-17.93-8.59,13.32,13.32,0,0,0-6.69,2.13L294,198.5a18,18,0,0,0-4.63,7.94l-.64,4.78a17.92,17.92,0,0,0,2.46,9.09Z'
const MOUTH_FILL = 'M232,324a66.83,66.83,0,0,0,25.87,15.6,39.93,39.93,0,0,0,5.79,1.47,62,62,0,0,0,10.61,1.15A54.42,54.42,0,0,0,284.71,341a27.13,27.13,0,0,0,4.66-1.39,43.51,43.51,0,0,0,9.86-5,56.25,56.25,0,0,0,9.13-7.87A67.72,67.72,0,0,0,316,316.31a76.72,76.72,0,0,0,5.77-12.77,61.8,61.8,0,0,0,3-11.89,104.48,104.48,0,0,0,1.41-18.93A18.77,18.77,0,0,0,320.91,260a13.39,13.39,0,0,0-5.79-3.72,13.59,13.59,0,0,0-6.94-1.56c-4.65.21-9.48,1.74-12.73,5.28s-5.42,7.91-5.27,12.72a80.41,80.41,0,0,1-.6,13l.64-4.78a61.87,61.87,0,0,1-4.11,15.52l1.82-4.3a48.88,48.88,0,0,1-6.12,10.66l2.81-3.65a37.71,37.71,0,0,1-6.64,6.72l3.64-2.81a27.73,27.73,0,0,1-6,3.56l4.3-1.81a27.37,27.37,0,0,1-6.79,1.76l4.78-.64a32.69,32.69,0,0,1-8.09-.05l4.78.64a41.52,41.52,0,0,1-10.3-2.87l4.3,1.82a50.39,50.39,0,0,1-10.79-6.29l3.64,2.81a41.59,41.59,0,0,1-4-3.49,18.6,18.6,0,0,0-12.73-5.28,13.53,13.53,0,0,0-6.93,1.56,13.36,13.36,0,0,0-5.8,3.72c-3.15,3.43-5.48,7.93-5.27,12.72A18.69,18.69,0,0,0,232,324Z'

/** One full draw → face pop cycle (ms). Keep in sync with CSS keyframe timings. */
export const LOGO_ANIM_MS = 1250
const LOOP_GAP_MS = 700

type LogoSize = 'sm' | 'md' | 'lg'

type CalojoyLogoProps = {
  /** Play the draw + face animation. Default true. */
  animate?: boolean
  /** Replay while mounted (session splash). Implies animate. */
  loop?: boolean
  size?: LogoSize
  className?: string
  /** Show the “Calojoy” wordmark under the mark. */
  wordmark?: boolean
}

/**
 * Shared brand mark + draw animation.
 * Reuse anywhere (session splash, login, plan loading) via this component only.
 */
export function CalojoyLogo({
  animate = true,
  loop = false,
  size = 'lg',
  className = '',
  wordmark = false,
}: CalojoyLogoProps) {
  const shouldAnimate = animate || loop
  const cRef = useRef<SVGPathElement>(null)
  const [playId, setPlayId] = useState(0)
  const [drawn, setDrawn] = useState(!shouldAnimate)

  useEffect(() => {
    if (!shouldAnimate) {
      setDrawn(true)
      return
    }

    let cancelled = false
    let holdTimer = 0
    let loopTimer = 0

    const run = () => {
      if (cancelled) return
      setDrawn(false)
      setPlayId((value) => value + 1)
      holdTimer = window.setTimeout(() => {
        if (cancelled) return
        setDrawn(true)
        if (loop) {
          loopTimer = window.setTimeout(run, LOOP_GAP_MS)
        }
      }, LOGO_ANIM_MS)
    }

    run()
    return () => {
      cancelled = true
      window.clearTimeout(holdTimer)
      window.clearTimeout(loopTimer)
    }
  }, [shouldAnimate, loop])

  useEffect(() => {
    if (cRef.current) {
      cRef.current.style.setProperty('--draw-length', `${cRef.current.getTotalLength()}`)
    }
  }, [playId, shouldAnimate])

  const playing = shouldAnimate && !drawn

  return (
    <div className={`calojoy-brand size-${size} ${className}`}>
      <div className={`calojoy-logo ${playing ? 'is-animated' : 'is-static'} ${drawn ? 'is-drawn' : ''}`}>
        <svg key={playId} viewBox="0 0 466.68 501.56" role="img" aria-label="Calojoy">
          <path
            ref={cRef}
            className="logo-c"
            d={C_PATH}
            fill="none"
            stroke="#ffc83d"
            strokeWidth="116"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
          <path className="logo-eye logo-eye-left" d={LEFT_EYE} fill="#1d2021" />
          <path className="logo-eye logo-eye-right" d={RIGHT_EYE} fill="#1d2021" />
          <path className="logo-mouth" d={MOUTH_FILL} fill="#1d2021" />
          {playing && (
            <circle className="logo-pen logo-pen-c" r="15">
              <animateMotion dur="0.52s" begin="0.06s" fill="freeze" rotate="auto" path={C_PATH} />
            </circle>
          )}
        </svg>
      </div>
      {wordmark && <p className="brand-wordmark">Calojoy</p>}
    </div>
  )
}

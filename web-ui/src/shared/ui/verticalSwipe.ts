/** Distance a finger has to travel for a vertical swipe to count, in CSS pixels. */
export const SWIPE_THRESHOLD_PX = 48

export type SwipeDirection = 'up' | 'down'

export interface VerticalSwipeHandlers {
  onTouchstart: (event: TouchEvent) => void
  onTouchend: (event: TouchEvent) => void
}

/** Touch handlers that report a vertical swipe longer than the threshold. */
export function verticalSwipe(onSwipe: (direction: SwipeDirection) => void): VerticalSwipeHandlers {
  let startY: number | null = null
  return {
    onTouchstart(event) {
      startY = event.touches[0]?.clientY ?? null
    },
    onTouchend(event) {
      const endY = event.changedTouches[0]?.clientY
      if (startY !== null && endY !== undefined) {
        const distance = endY - startY
        if (Math.abs(distance) >= SWIPE_THRESHOLD_PX) {
          onSwipe(distance > 0 ? 'down' : 'up')
        }
      }
      startY = null
    },
  }
}

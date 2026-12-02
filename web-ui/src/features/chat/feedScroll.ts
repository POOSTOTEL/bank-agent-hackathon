/** Within this distance of the end the user counts as reading the latest messages. */
export const NEAR_END_PX = 96

/** Attribute that marks a feed item whose position can be kept while older messages load. */
export const ANCHOR_ATTRIBUTE = 'data-anchor-id'

/** The message the user is reading and how far below the top of the feed it starts. */
export interface ScrollAnchor {
  id: string
  offset: number
}

export function isNearEnd(scroller: HTMLElement): boolean {
  return scroller.scrollHeight - scroller.scrollTop - scroller.clientHeight <= NEAR_END_PX
}

function anchors(scroller: HTMLElement): HTMLElement[] {
  return Array.from(scroller.querySelectorAll<HTMLElement>(`[${ANCHOR_ATTRIBUTE}]`))
}

/** The first message still visible at the top of the feed. */
export function captureAnchor(scroller: HTMLElement): ScrollAnchor | null {
  const top = scroller.getBoundingClientRect().top
  for (const item of anchors(scroller)) {
    const rect = item.getBoundingClientRect()
    const id = item.getAttribute(ANCHOR_ATTRIBUTE)
    if (rect.bottom > top && id !== null) {
      return { id, offset: rect.top - top }
    }
  }
  return null
}

/**
 * Scrolls so that the anchored message is again `offset` below the top of the feed. Unlike the
 * change of `scrollHeight`, this also holds when content above the anchor changed in other ways,
 * such as the "load older" button giving way to the start of the history.
 */
export function restoreAnchor(scroller: HTMLElement, anchor: ScrollAnchor): boolean {
  const item = anchors(scroller).find((candidate) => candidate.getAttribute(ANCHOR_ATTRIBUTE) === anchor.id)
  if (item === undefined) {
    return false
  }
  const offset = item.getBoundingClientRect().top - scroller.getBoundingClientRect().top
  scroller.scrollTop += offset - anchor.offset
  return true
}

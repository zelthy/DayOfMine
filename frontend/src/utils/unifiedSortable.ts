import Sortable, { type Options } from 'sortablejs'

export const TOUCH_DRAG_MEDIA_QUERY = '(pointer: coarse), (max-width: 767px)'
const MOBILE_QUERY = TOUCH_DRAG_MEDIA_QUERY

export function isTouchDragDisabled() {
  return typeof window !== 'undefined' && typeof window.matchMedia === 'function'
    ? window.matchMedia(MOBILE_QUERY).matches
    : false
}

const DEFAULT_FILTER =
  'button, input, textarea, select, a, .el-button, .el-input, .el-select, .el-autocomplete, .el-checkbox'

export function createUnifiedSortable(el: HTMLElement, options: Options = {}): Sortable {
  const userFilter =
    typeof options.filter === 'string' && options.filter.trim()
      ? `${DEFAULT_FILTER}, ${options.filter}`
      : DEFAULT_FILTER

  return Sortable.create(el, {
    animation: 185,
    easing: 'cubic-bezier(0.2, 0.8, 0.2, 1)',
    forceFallback: true,
    fallbackOnBody: false,
    fallbackTolerance: 4,
    swapThreshold: 0.65,
    invertSwap: true,
    invertedSwapThreshold: 0.65,
    scroll: true,
    scrollSensitivity: 44,
    scrollSpeed: 10,
    preventOnFilter: false,
    ...options,
    disabled: Boolean(options.disabled) || isTouchDragDisabled(),
    filter: typeof options.filter === 'function' ? options.filter : userFilter,
    ghostClass: 'drag-b-ghost',
    chosenClass: 'drag-b-chosen',
    dragClass: 'drag-b-fallback',
    fallbackClass: 'drag-b-fallback',
  })
}

const FALLBACK_SRC = '/images/no-image.svg'

/**
 * <img onError> 공용 핸들러 — 이미지를 못 불러오면 대체 이미지로 한 번만 교체한다.
 * 대체 이미지마저 실패하면 onError가 다시 불리므로, 표시를 남겨 무한 재요청을 막는다.
 */
export const showFallbackImage = (e) => {
  const img = e.currentTarget
  if (img.dataset.fallback) return
  img.dataset.fallback = 'true'
  img.src = FALLBACK_SRC
}

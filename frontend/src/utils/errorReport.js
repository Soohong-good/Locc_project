// 프론트엔드 에러를 백엔드(/api/error-report)로 전송한다.
// axios client 인터셉터(토큰 갱신·리다이렉트)를 거치지 않도록 fetch를 직접 쓴다.
const reported = new Set() // 세션 내 같은 에러 중복 전송 방지

export const sendErrorReport = (type, message, stack) => {
  const key = `${type}:${message}`
  if (reported.has(key)) return
  reported.add(key)

  fetch('/api/error-report', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    credentials: 'include',
    body: JSON.stringify({ type, message, stack, url: window.location.href }),
  }).catch(() => {})
}

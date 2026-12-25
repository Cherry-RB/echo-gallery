let generation = 0

// 同一帳號重新登入或重設 demo，也必須使舊請求失效。
export function invalidateAuthSession() { generation++ }

export function captureAuthSession() {
  const captured = generation
  const owner = localStorage.getItem('id')
  const token = localStorage.getItem('token')
  return () => generation === captured
    && localStorage.getItem('id') === owner
    && localStorage.getItem('token') === token
}

export type AuthSessionGuard = ReturnType<typeof captureAuthSession>

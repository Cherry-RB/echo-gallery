import { onActivated, onDeactivated, ref } from 'vue'

export function useViewActive() {
  const active = ref(true)
  onActivated(() => { active.value = true })
  onDeactivated(() => { active.value = false })
  return active
}

import { nextTick, onBeforeUnmount, type Ref } from 'vue'
import { useRouter } from 'vue-router'
import type AppDialog from '../components/AppDialog.vue'

export function useDialogNavigationGuard(
  dialog: Ref<InstanceType<typeof AppDialog> | undefined>,
  visible: () => boolean,
  returnFromChild?: () => boolean | Promise<boolean>,
  dirty: () => boolean = () => false,
) {
  const remove = useRouter().beforeEach(async () => {
    if (!visible()) return true
    if (await returnFromChild?.()) return false
    await nextTick()
    return !visible() || (await dialog.value?.confirmNavigation()) === true
  })
  const beforeUnload = (event: BeforeUnloadEvent) => {
    if (visible() && dirty()) { event.preventDefault(); event.returnValue = '' }
  }
  window.addEventListener('beforeunload', beforeUnload)
  onBeforeUnmount(() => { remove(); window.removeEventListener('beforeunload', beforeUnload) })
}

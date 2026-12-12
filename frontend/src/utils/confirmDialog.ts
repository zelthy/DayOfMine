import { ElMessageBox } from 'element-plus'

export function confirmDelete(title: string, message: string, confirmText = '删除') {
  return ElMessageBox.confirm(message, title, {
    type: 'warning',
    confirmButtonText: confirmText,
    cancelButtonText: '取消',
    confirmButtonClass: 'el-button--danger confirm-danger-btn',
    customClass: 'app-confirm-box app-confirm-danger',
  })
}

export function confirmAction(
  title: string,
  message: string,
  confirmText = '确定',
  cancelText = '取消'
) {
  return ElMessageBox.confirm(message, title, {
    type: 'warning',
    confirmButtonText: confirmText,
    cancelButtonText: cancelText,
    customClass: 'app-confirm-box',
  })
}

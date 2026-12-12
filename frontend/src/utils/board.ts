export function moveBoardOptimistically<T extends { id: number; boardStage?: string }>(
  items: T[], id: number, boardStage: string,
): { next: T[]; rollback: () => T[] } {
  const snapshot = items.map((item) => ({ ...item }))
  return {
    next: items.map((item) => (item.id === id ? { ...item, boardStage } : item)),
    rollback: () => snapshot,
  }
}

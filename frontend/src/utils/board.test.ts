import { describe, expect, it } from 'vitest'
import { moveBoardOptimistically } from './board'

describe('board optimistic move', () => {
  it('moves a board stage and can roll back', () => {
    const original = [{ id: 1, boardStage: 'submitted' }]
    const move = moveBoardOptimistically(original, 1, 'hired')
    expect(move.next[0].boardStage).toBe('hired')
    expect(move.rollback()[0].boardStage).toBe('submitted')
  })
})

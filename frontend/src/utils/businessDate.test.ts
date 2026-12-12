import { expect, it } from 'vitest'
import { businessDateString } from './businessDate'

it('changes the business date at midnight in Shanghai', () => {
  expect(businessDateString(new Date('2026-11-23T15:59:59Z'))).toBe('2026-11-23')
  expect(businessDateString(new Date('2026-11-23T16:00:00Z'))).toBe('2026-11-24')
})

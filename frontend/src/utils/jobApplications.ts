import { api } from '../api/client'
import type { Status } from '../types'

export type BoardStageKey = 'waiting' | 'submitted' | 'interviewing' | 'hired'

export const boardStageGroups: { key: BoardStageKey; label: string; hint: string; color: string }[] = [
  { key: 'waiting', label: '待投递', hint: '收藏和等待投递的岗位', color: '#ac720d' },
  { key: 'submitted', label: '已投递', hint: '已提交、笔试及已结束岗位', color: '#607995' },
  { key: 'interviewing', label: '面试中', hint: '正在推进的面试阶段', color: '#245ea8' },
  { key: 'hired', label: '已录取', hint: '已经拿到录用结果', color: '#26734e' },
]

export const builtInStatusLabels: Record<string, string> = {
  FAVORITE: '待关注',
  WAITING: '待投递',
  APPLIED: '已投递',
  WRITTEN_TEST: '笔试',
  INTERVIEW_1: '一面',
  INTERVIEW_2: '二面',
  FINAL_INTERVIEW: '终面',
  HR_INTERVIEW: 'HR 面',
  OFFER: '已录取',
  REJECTED: '拒绝',
  WITHDRAWN: '已放弃',
}

export const recruitmentLabels: Record<string, string> = {
  DAILY_INTERNSHIP: '日常实习',
  SUMMER_INTERNSHIP: '暑期实习',
  SPRING: '春招',
  AUTUMN: '秋招',
  SOCIAL: '社招',
}

export async function saveApplicationStatusOrder(statuses: readonly Status[]) {
  await Promise.all(statuses.map((status, sortOrder) => api.put('/application-statuses/' + status.id, {
    code: status.code,
    name: status.name,
    color: status.color,
    boardStage: status.boardStage,
    sortOrder,
  })))
}

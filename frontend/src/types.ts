export interface User { id:number; username:string; email:string; displayName:string; role:string }
export interface Page<T>{content:T[];totalElements:number;totalPages:number;number:number;size:number}
export interface StudyRoadmap{id:number;name:string;sortOrder:number;goal?:string|null;quickLinksJson?:string|null}
export interface Direction{id:number;roadmapId?:number|null;stageCode?:string;name:string;goal?:string;color:string;status:string;sortOrder:number;archived:boolean}
export interface Plan{id:number;directionId:number;sortOrder?:number;title:string;startDate?:string;targetDate?:string;status:string;priority:string;progress:number;resources?:string;notes?:string}
export interface Job{id:number;companyName:string;companyShortName?:string;positionName:string;recruitmentType:string;location?:string;salaryRange?:string;jdText?:string;jdUrl?:string;channel?:string;resumeVersion?:string;appliedDate?:string;deadline?:string;statusCode:string;boardStage?:'waiting'|'submitted'|'interviewing'|'hired';boardSortOrder?:number;contactName?:string;contactDetails?:string;followUpDate?:string;priority:string;notes?:string;version:number}
export interface Status{id:number;code:string;name:string;color:string;boardStage?:'waiting'|'submitted'|'interviewing'|'hired';sortOrder:number;defaultStatus:boolean}
export interface Interview{id:number;applicationId:number;roundNumber:number;roundName:string;interviewStatus:'WAITING'|'SCHEDULED'|'COMPLETED'|'CANCELLED';scheduledAt?:string;format:string;locationOrLink?:string;interviewer?:string;questions?:string;answers?:string;score?:number;retrospective?:string;result?:string;nextAction?:string}
export type TodoRepeatRule = 'NONE'|'DAILY'|'WEEKLY'|'MONTHLY'|'CUSTOM'
export type TodoRepeatUnit = 'NONE'|'DAY'|'WEEK'|'MONTH'|'YEAR'
export interface TodoItem {id:number;title:string;dueDate?:string|null;dueTime?:string|null;repeatRule:TodoRepeatRule;repeatInterval:number;repeatUnit:TodoRepeatUnit;repeatLabel:string;repeatDetail:string;section:'TODAY'|'UPCOMING'|'PENDING'|'COMPLETED';occurrenceDate?:string|null;completed:boolean;sortOrder?:number}


export type SupplementStatus = 'ACTIVE' | 'PAUSED'
export interface SupplementIngredient { id: number; key: string; name: string; amountPerUnit: number; unit: string; dailyIngredientAmount: number; dailyIngredientUnit: string; iuConversionFactor: number | null; iuConversionUnit: string | null }
export interface Supplement { id: number; name: string; description: string | null; dailyAmount: number; unit: string; remark: string | null; status: SupplementStatus; sortOrder: number; ingredientsExpanded: boolean; ingredients: SupplementIngredient[] }
export interface NutrientSummary { key: string; name: string; amount: number; unit: string; sources: string[]; orderKey: string; sortOrder: number }
export interface IngredientOption { ingredientKey: string; ingredientName: string; unit: string; iuConversionFactor: number | null; iuConversionUnit: string | null }

import axios from 'axios'
import { ElMessage } from 'element-plus'

let accessToken: string | null = null
let refreshing: Promise<string> | null = null
export const setAccessToken=(token:string|null)=>{accessToken=token}
export const api=axios.create({baseURL:'/api/v1',withCredentials:true,timeout:20000})
function requestId(){return globalThis.crypto?.randomUUID?.()??`${Date.now()}-${Math.random().toString(16).slice(2)}`}
api.interceptors.request.use(config=>{if(accessToken)config.headers.Authorization=`Bearer ${accessToken}`;config.headers['X-Request-ID']=requestId();return config})
api.interceptors.response.use(r=>r,async error=>{const request=error.config;if(error.response?.status===401&&!request?._retried&&!request?.url?.includes('/auth/')){request._retried=true;try{refreshing??=api.post('/auth/refresh').then(r=>{setAccessToken(r.data.accessToken);return r.data.accessToken}).finally(()=>{refreshing=null});const token=await refreshing;request.headers.Authorization=`Bearer ${token}`;return api(request)}catch{setAccessToken(null);if(location.pathname!='/login')location.href='/login'}}const message=error.response?.data?.message||error.response?.data?.detail||'网络请求失败';if(!request?._silent){ElMessage.error(message);(error as {_toastShown?:boolean})._toastShown=true}return Promise.reject(error)})

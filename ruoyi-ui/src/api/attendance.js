import request, { download } from '@/utils/request'
const root = '/attendance/'
export const loadProfile = () => request({url:root+'profile'})
export const listRows = (mode,params) => request({url:root+'list/'+mode,params})
export const perform = (path,data,method='post') => request({url:root+path,method,data})
export const exportRows = (mode,params) => download(root+'export/'+mode,params,'考勤中心-'+mode+'.xlsx')

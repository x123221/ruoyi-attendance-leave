// 仅用于独立课程演示库。测试会新增并删除一条本人草稿。
import assert from 'node:assert/strict'
const host='http://127.0.0.1:8097'
async function login(username){
  const result=await fetch(host+'/login',{method:'POST',headers:{'Content-Type':'application/json'},
    body:JSON.stringify({username,password:'admin123'})}).then(r=>r.json())
  assert.ok(result.token,result.msg)
  return async(path,data,method=data?'POST':'GET')=>{
    const response=await fetch(host+'/attendance/'+path,{method,headers:{Authorization:'Bearer '+result.token,
      'Content-Type':'application/json'},body:data?JSON.stringify(data):undefined})
    return response.json()
  }
}
const worker=await login('lin'), leader=await login('zhou')
function expect(r,code,label){
  console.log(label,r.code,r.msg)
  assert.equal(r.code,code)
}
const draft={kind:'年假',startDay:'2030-04-01',endDay:'2030-04-11',reason:'额度边界测试'+Date.now()}
expect(await worker('save',draft),200,'新增')
const find=async()=> (await worker('list/leave?page=1&key='+encodeURIComponent(draft.reason))).data.rows[0]
const {id}=await find()
const submit=()=>worker('submit/'+id,{},'POST')
try {
  assert.match((await submit()).msg,/余额不足/)
  console.log('超额拦截通过')
  const row=(await worker('list/leave?page=1&state='+encodeURIComponent('已通过'))).data.rows[0]
  const edit={...draft,id,startDay:row.startDay,endDay:row.endDay,kind:'事假'}
  expect(await worker('save',edit),200,'编辑')
  assert.equal((await find()).kind,'事假')
  assert.match((await submit()).msg,/重叠/)
  console.log('日期冲突拦截通过')
  expect(await leader(String(id),null,'DELETE'),500,'跨账号删除被拒')
  expect(await worker('review/'+row.id,{approve:true,opinion:'测试'}),403,'普通员工越权被拒')
  expect(await leader('review/'+row.id,{approve:false,opinion:'测试'}),500,'重复审批被拒')
  assert.equal((await worker('list/clock?page=2')).data.rows.length>0,true)
  console.log('考勤分页通过')
} finally {
  expect(await worker(String(id),null,'DELETE'),200,'删除')
  assert.equal(await find(),undefined)
}

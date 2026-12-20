<template>
  <main class="desk">
    <section class="banner">
      <div><small>{{ info.team }}　/　{{ info.staff_no }}　·　{{ info.nick_name }}</small>
        <h2>{{ title }}</h2>
        <span>{{ info.today }}　{{ clock?'标准班次 09:00 — 18:00':review?'仅显示本组其他成员的已提交申请':'按自然日计假，待审批年假预占额度' }}</span>
      </div>
      <div class="metric" v-if="clock"><small>本月打卡</small><strong>{{ info.days }} 天</strong></div>
      <div class="metric" v-if="clock"><small>本月迟到或早退</small><strong>{{ info.abnormal }} 天</strong></div>
      <div class="metric" v-if="!review"><small>本人本年可用年假</small><strong>{{ info.remaining }} / {{ info.quota }} 天</strong></div>
      <div class="metric" v-if="!clock && !review"><small>本人待审批</small><strong>{{ info.waiting }} 单</strong></div>
      <div class="metric" v-if="review"><small>符合条件</small><strong>{{ total }} 单</strong></div>
    </section>
    <section class="panel">
      <div class="bar">
        <el-input v-model="key" clearable :placeholder="clock?'日期，如 2026-12':'姓名、假别、事由或开始日期'" style="width:235px" @keyup.enter="search" @clear="search"/>
        <el-select v-model="state" clearable placeholder="全部状态" style="width:130px" @change="search">
          <el-option v-for="s in states" :key="s" :value="s" :label="s"/>
        </el-select>
        <el-button type="primary" icon="Search" @click="search">查询</el-button>
        <el-button @click="key='';state='';search()">重置</el-button>
        <div style="flex:1"></div>
        <template v-if="clock">
          <el-button type="primary" @click="punch(false)">上班签到</el-button>
          <el-button type="success" @click="punch(true)">下班签退</el-button>
        </template>
        <el-button v-else-if="!review" type="primary" icon="Plus" @click="edit()">新增请假</el-button>
        <el-button icon="Download" @click="exportRows(mode,filters)">导出</el-button>
      </div>
      <el-table :data="rows" stripe v-loading="busy" empty-text="暂无符合条件的记录">
        <template v-if="clock">
          <el-table-column prop="dayText" label="考勤日期"/>
          <el-table-column prop="arrival" label="上班时间"/>
          <el-table-column prop="departure" label="下班时间"/>
        </template>
        <template v-else>
          <el-table-column prop="id" label="单号" width="62"/>
          <el-table-column prop="applicant" label="姓名" width="78"/>
          <el-table-column prop="kind" label="假别" width="68"/>
          <el-table-column label="请假区间" width="218"><template #default="{row}">{{ row.startDay }} 至 {{ row.endDay }}</template></el-table-column>
          <el-table-column prop="duration" label="天数" width="62"/>
          <el-table-column prop="reason" label="事由" min-width="125" show-overflow-tooltip/>
        </template>
        <el-table-column label="状态" :width="clock?180:100">
          <template #default="{row}"><el-tag :type="tone(row.state)">{{ row.state }}</el-tag></template>
        </el-table-column>
        <el-table-column v-if="!clock" label="操作" width="180">
          <template #default="{row}">
            <template v-if="row.state==='草稿'">
              <el-button link type="primary" @click="edit(row)">编辑</el-button>
              <el-button link type="success" @click="change(row,false)">提交</el-button>
              <el-button link type="danger" @click="change(row,true)">删除</el-button>
            </template>
            <el-button v-else link type="primary" @click="detail(row)">{{ review && row.state==='待审批'?'审批':'查看详情' }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pages"><el-pagination background layout="total, prev, pager, next" :page-size="8" :total="total" v-model:current-page="page" @current-change="load"/></div>
    </section>
    <el-dialog v-model="editing" :title="form.id?'编辑请假草稿':'新增请假'" width="510px" append-to-body>
      <el-form label-width="82px">
        <el-form-item label="请假类型"><el-radio-group v-model="form.kind"><el-radio-button v-for="k in ['年假','事假','病假']" :key="k" :value="k">{{ k }}</el-radio-button></el-radio-group></el-form-item>
        <el-form-item label="起止日期"><el-date-picker v-model="dates" type="daterange" value-format="YYYY-MM-DD" range-separator="至" start-placeholder="开始日期" end-placeholder="结束日期"/></el-form-item>
        <el-form-item label="请假事由"><el-input v-model="form.reason" type="textarea" :rows="3" maxlength="150" show-word-limit/></el-form-item>
        <el-alert title="保存后仍为草稿，提交后才会进入审批。" :closable="false"/>
      </el-form>
      <template #footer><el-button @click="editing=false">取消</el-button><el-button type="primary" @click="save">保存草稿</el-button></template>
    </el-dialog>
    <el-dialog v-model="show" :title="canReview?'处理请假申请':'请假详情'" width="510px" append-to-body>
      <p>{{ selected.applicant }}　/　{{ selected.kind }}　·　{{ selected.duration }} 天　<el-tag>{{ selected.state }}</el-tag></p>
      <p>{{ selected.startDay }} 至 {{ selected.endDay }}</p>
      <p>事由　{{ selected.reason }}</p>
      <el-input v-if="canReview" v-model="opinion" type="textarea" :rows="3" placeholder="填写审批意见" maxlength="150"/>
      <template v-else-if="selected.handler"><el-divider/><p>审批人　{{ selected.handler }}　{{ selected.handled }}</p><p>意见　{{ selected.opinion }}</p></template>
      <template v-if="canReview" #footer><el-button type="danger" plain @click="decide(false)">驳回</el-button><el-button type="primary" @click="decide(true)">通过</el-button></template>
    </el-dialog>
  </main>
</template>
<script setup>
import { ElMessage, ElMessageBox } from 'element-plus'
import { loadProfile, listRows, perform, exportRows } from '@/api/attendance'
const { mode } = defineProps({mode:String})
const clock=mode==='clock', review=mode==='review'
const title=clock?'考勤打卡':review?'请假审批':'我的请假'
const states=clock?['正常','迟到','早退','迟到早退','未签退']:[...(review?[]:['草稿']),'待审批','已通过','已驳回']
const tone=s=>['正常','已通过'].includes(s)?'success':s==='草稿'?'info':s==='待审批'||s==='未签退'?'warning':'danger'
const info=ref({}), rows=ref([]), total=ref(0), page=ref(1), busy=ref(false)
const key=ref(''), state=ref(review?'待审批':''), filters=ref({key:'',state:state.value})
const form=ref({}), dates=ref([]), editing=ref(false), show=ref(false), selected=ref({}), opinion=ref('')
const canReview=computed(()=>review && selected.value.state==='待审批')
let serial=0
async function load(){
  const token=++serial
  busy.value=true
  try{
    const [p,r]=await Promise.all([loadProfile(),listRows(mode,{...filters.value,page:page.value})])
    if(token!==serial) return
    info.value=p.data
    rows.value=r.data.rows
    total.value=r.data.total
  }finally{if(token===serial) busy.value=false}
}
function search(){
  filters.value={key:key.value.trim(),state:state.value||''}
  page.value=1
  load()
}
function edit(row){
  form.value=row?{id:row.id,kind:row.kind,reason:row.reason}:{kind:'年假',reason:''}
  dates.value=row?[row.startDay,row.endDay]:[]
  editing.value=true
}
function detail(row){selected.value=row; opinion.value='';show.value=true}
async function action(path,data,method){
  await perform(path,data,method)
  editing.value=show.value=false
  ElMessage.success('操作成功')
  search()
}
function save(){
  if(!dates.value?.length||!form.value.reason.trim())return ElMessage.warning('请填写日期和事由')
  action('save',{...form.value,startDay:dates.value[0],endDay:dates.value[1]})
}
function decide(approve){
  if(!opinion.value.trim())return ElMessage.warning('请填写审批意见')
  action('review/'+selected.value.id,{approve,opinion:opinion.value})
}
async function change(row,del){
  if(await ElMessageBox.confirm(del?'确认删除该草稿？':'提交后无法再编辑，确认提交？','操作确认').catch(()=>false))
    action((del?'':'submit/')+row.id,null,del?'delete':'post')
}
function punch(out){action('clock/'+out)}
onMounted(load)
</script>
<style scoped>
.desk{background:#f3f6fa;padding:24px;min-height:calc(100vh - 90px);color:#243650}
.banner,.bar,.pages{display:flex;align-items:center;gap:12px;flex-wrap:wrap}
.banner{background:linear-gradient(112deg,#14345c,#176b80);color:white;border-radius:12px;padding:25px 32px;margin-bottom:20px}
.banner>div:first-child{flex:1;min-width:260px}
.banner h2{margin:9px 0;font-size:25px;color:white;font-weight:600}
.banner span,small{font-size:14px;color:#d3e8f6}
.metric{border-left:1px solid #ffffff40;padding:8px 24px}
strong{display:block;font-size:23px;margin-top:9px}
.panel{padding:22px;background:white;border-radius:12px}
.bar{margin-bottom:20px}
.bar .el-button{margin:0}
.pages{justify-content:flex-end;margin-top:20px;overflow:auto}
p{overflow-wrap:anywhere;line-height:1.7}
</style>

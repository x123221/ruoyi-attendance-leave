<template>
  <div class="app-container">
    <h2>员工考勤与请假审批系统</h2>
    <p>系统作者：徐宏伟</p>
    <p>从考勤中心进入对应业务，或选择以下快捷入口。</p>
    <el-button v-hasPermi="['att:clock:list']" type="primary" @click="$router.push('/attendance/clock')">考勤打卡</el-button>
    <el-button v-hasPermi="['att:leave:list']" @click="$router.push('/attendance/leave')">我的请假</el-button>
    <el-button v-hasPermi="['att:review:list']" @click="$router.push('/attendance/review')">请假审批</el-button>
  </div>
</template>

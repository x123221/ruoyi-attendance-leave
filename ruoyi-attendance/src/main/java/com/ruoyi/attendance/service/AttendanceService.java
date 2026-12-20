package com.ruoyi.attendance.service;

import java.time.LocalDate;
import java.util.*;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AttendanceService {
    private final JdbcTemplate db;
    public AttendanceService(JdbcTemplate db) { this.db = db; }
    public record Draft(Long id, String kind, LocalDate startDay, LocalDate endDay, String reason) {}
    public record Decision(boolean approve, String opinion) {}

    private void require(boolean condition, String message) {
        if (!condition) throw new ServiceException(message);
    }

    private long staff(boolean lock) {
        long uid = SecurityUtils.getUserId();
        require(!db.queryForList("select user_id from att_staff where user_id=?" +
                (lock ? " for update" : ""), uid).isEmpty(), "请先关联员工档案");
        return uid;
    }

    private int balance(long uid, int year) {
        return db.queryForObject("""
            select quota - (select coalesce(sum(datediff(end_day,start_day)+1),0)
            from att_leave where staff_id=? and year(start_day)=?
            and kind='年假' and state in ('待审批','已通过'))
            from att_staff where user_id=?
            """, Integer.class, uid, year, uid);
    }

    public Map<String,Object> profile() {
        long uid = staff(false);
        var info = db.queryForMap("""
            select s.staff_no,s.team,s.quota,u.nick_name,date_format(curdate(),'%Y-%m-%d') today,
            (select count(*) from att_leave where staff_id=s.user_id and state='待审批') waiting,
            (select count(*) from att_clock where staff_id=s.user_id and
            date_format(work_day,'%Y%m')=date_format(curdate(),'%Y%m')) days,
            (select count(*) from att_clock where staff_id=s.user_id and
            date_format(work_day,'%Y%m')=date_format(curdate(),'%Y%m') and
            (time_in>'09:00' or time_out<'18:00')) abnormal
            from att_staff s join sys_user u on s.user_id=u.user_id where s.user_id=?
            """,uid);
        info.put("remaining",balance(uid,LocalDate.now().getYear()));
        return info;
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void punch(boolean out) {
        long uid = staff(true);
        require(db.queryForObject("select count(*) from att_leave where staff_id=? and state='已通过' and curdate() between start_day and end_day",Integer.class,uid)==0,"今天已批准休假");
        if (out) {
            require(db.update("update att_clock set time_out=curtime() where staff_id=? and work_day=curdate() and time_out is null",uid)==1,"请先签到，且每天只能签退一次");
        } else {
            require(db.queryForObject("select count(*) from att_clock where staff_id=? and work_day=curdate()",Integer.class,uid)==0,"今日已签到");
            db.update("insert into att_clock(staff_id,work_day,time_in) values(?,curdate(),curtime())",uid);
        }
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void save(Draft d) {
        long uid=staff(true);
        require(d.kind()!=null && Set.of("年假","事假","病假").contains(d.kind()),"请选择假别");
        require(d.reason()!=null && !d.reason().isBlank() && d.reason().length()<=150,"事由需为1至150字");
        require(d.startDay()!=null && d.endDay()!=null && !d.endDay().isBefore(d.startDay())
            && d.startDay().getYear()==d.endDay().getYear(),"请检查日期，跨年请拆单");
        if(d.id()==null) {
            db.update("insert into att_leave(kind,start_day,end_day,reason,staff_id) values(?,?,?,?,?)",
                d.kind(),d.startDay(),d.endDay(),d.reason().trim(),uid);
        } else {
            require(db.update("update att_leave set kind=?,start_day=?,end_day=?,reason=? where staff_id=? and id=? and state='草稿'",
                d.kind(),d.startDay(),d.endDay(),d.reason().trim(),uid,d.id())==1,"仅能修改本人草稿");
        }
    }

    public void delete(long id) {
        require(db.update("delete from att_leave where id=? and staff_id=? and state='草稿'",id,staff(false))==1,"仅能删除本人草稿");
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void submit(long id) {
        long uid=staff(true);
        var rows=db.queryForList("select * from att_leave where staff_id=? and id=? and state='草稿' for update",uid,id);
        require(rows.size()==1,"仅能提交本人草稿");
        var row=rows.get(0);
        LocalDate start=LocalDate.parse(row.get("start_day").toString());
        LocalDate end=LocalDate.parse(row.get("end_day").toString());
        require(!start.isBefore(LocalDate.now()),"起始日已过");
        require(db.queryForObject("""
            select count(*) from att_leave where staff_id=? and state in ('待审批','已通过')
            and start_day<=? and end_day>=?
            """,Integer.class,uid,end,start)==0,"与待审批或已通过的申请日期重叠");
        require(db.queryForObject("select count(*) from att_clock where staff_id=? and work_day between ? and ?",Integer.class,uid,start,end)==0,"请假期间已有打卡记录");
        if("年假".equals(row.get("kind"))) {
            require(end.toEpochDay()-start.toEpochDay()+1<=balance(uid,start.getYear()),"年假余额不足");
        }
        db.update("update att_leave set state='待审批' where id=?",id);
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void review(long id,Decision d) {
        long reviewer=SecurityUtils.getUserId();
        require(d.opinion()!=null && !d.opinion().isBlank() && d.opinion().length()<=150,"请输入1至150字意见");
        var ids=db.queryForList("select staff_id from att_leave where id=?",Long.class,id);
        require(!ids.isEmpty() && ids.get(0)!=reviewer,"不能审批本人或无效申请");
        long owner=ids.get(0);
        db.queryForObject("select user_id from att_staff where user_id=? for update",Long.class,owner);
        require(db.queryForObject("select count(*) from att_staff a join att_staff b on a.team=b.team where a.user_id=? and b.user_id=?",Integer.class,owner,reviewer)==1,"仅能审批本组申请");
        if(d.approve()) require(db.queryForObject("""
            select count(*) from att_clock c join att_leave l on c.staff_id=l.staff_id
            where l.id=? and c.work_day between l.start_day and l.end_day
            """,Integer.class,id)==0,"已有出勤记录，请驳回核实");
        require(db.update("update att_leave set state=? where id=? and state='待审批'",
                d.approve()?"已通过":"已驳回",id)==1,"该申请不在待审批状态");
        db.update("insert into att_review(leave_id,reviewer,opinion) values(?,?,?)",id,reviewer,d.opinion().trim());
    }
}


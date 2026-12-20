package com.ruoyi.attendance.controller;

import java.util.*;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import com.ruoyi.attendance.service.AttendanceService;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;

@RestController
@RequestMapping("/attendance")
public class AttendanceController {
    private final AttendanceService service;
    private final JdbcTemplate db;
    public AttendanceController(AttendanceService service,JdbcTemplate db) {
        this.service=service;
        this.db=db;
    }

    @GetMapping("/profile")
    public AjaxResult profile(){ return AjaxResult.success(service.profile()); }

    @PreAuthorize("@ss.hasPermi('att:clock:list')")
    @PostMapping("/clock/{out}")
    public AjaxResult clock(@PathVariable("out") boolean out) {
        service.punch(out);
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('att:leave:list')")
    @PostMapping("/save")
    public AjaxResult save(@RequestBody AttendanceService.Draft draft) {
        service.save(draft);
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('att:leave:list')")
    @DeleteMapping("/{id}")
    public AjaxResult delete(@PathVariable("id") long id) {
        service.delete(id);
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('att:leave:list')")
    @PostMapping("/submit/{id}")
    public AjaxResult submit(@PathVariable("id") long id) {
        service.submit(id);
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('att:review:list')")
    @PostMapping("/review/{id}")
    public AjaxResult review(@PathVariable("id") long id,@RequestBody AttendanceService.Decision decision) {
        service.review(id,decision);
        return AjaxResult.success();
    }

    private String query(String mode) {
        if(!Set.of("clock","leave","review").contains(mode) || !SecurityUtils.hasPermi("att:"+mode+":list"))
            throw new ServiceException("无查询权限");
        String source = mode.equals("clock") ? """
            select id,date_format(work_day,'%Y-%m-%d') dayText,time_format(time_in,'%H:%i:%s') arrival,
            coalesce(time_format(time_out,'%H:%i:%s'),'—') departure,
            case when time_in>'09:00' and time_out<'18:00' then '迟到早退'
            when time_in>'09:00' then '迟到' when time_out<'18:00' then '早退'
            when time_out is null then '未签退' else '正常' end state
            from att_clock where staff_id=?
            """ : """
            select l.id,u.nick_name applicant,l.kind,date_format(start_day,'%Y-%m-%d') startDay,
            date_format(end_day,'%Y-%m-%d') endDay,datediff(end_day,start_day)+1 duration,
            l.reason,l.state,v.nick_name handler,r.opinion,date_format(r.handled_at,'%Y-%m-%d %H:%i') handled
            from att_leave l join sys_user u on l.staff_id=u.user_id
            join att_staff a on a.user_id=l.staff_id left join att_review r on l.id=r.leave_id
            left join sys_user v on r.reviewer=v.user_id where
            """ + (mode.equals("leave") ? "l.staff_id=?" :
             "l.state<>'草稿' and exists(select 1 from att_staff b where b.user_id=? and b.team=a.team and b.user_id<>a.user_id)");
        return " from ("+source+") t where (?='' or state=?) and locate(?,"
            +(mode.equals("clock")?"dayText":"concat_ws(' ',applicant,kind,reason,startDay)")+")>0";
    }

    @GetMapping("/list/{mode}")
    public AjaxResult list(@PathVariable("mode") String mode,@RequestParam(value="state",defaultValue="") String state,
            @RequestParam(value="key",defaultValue="") String key,@RequestParam("page") int page) {
        String sql=query(mode);
        long uid=SecurityUtils.getUserId();
        return AjaxResult.success(Map.of("total",db.queryForObject("select count(*)"+sql,Long.class,uid,state,state,key),
            "rows",db.queryForList("select *"+sql+" order by id desc limit 8 offset ?",uid,state,state,key,8L*Math.max(0L,page-1L))));
    }

    @PostMapping("/export/{mode}")
    public void export(@PathVariable("mode") String mode,@RequestParam(value="state",defaultValue="") String state,
            @RequestParam(value="key",defaultValue="") String key,HttpServletResponse response) throws java.io.IOException {
        var data=db.queryForList("select *"+query(mode)+" order by id desc",SecurityUtils.getUserId(),state,state,key);
        try(var book=new XSSFWorkbook()) {
            var sheet=book.createSheet("考勤中心");
            String[] headers=(mode.equals("clock")?"编号 日期 上班 下班 状态":"编号 姓名 假别 开始 结束 天数 事由 状态 审批人 意见 处理时间").split(" ");
            var head=sheet.createRow(0);
            for(int i=0;i<headers.length;i++){
                head.createCell(i).setCellValue(headers[i]);
                sheet.setColumnWidth(i, i==6 || i==9 ? 9500 : 5000);
            }
            int n=1;
            for(var item:data) {
                var row=sheet.createRow(n++);
                int i=0;
                for(Object value:item.values()) row.createCell(i++).setCellValue(Objects.toString(value,""));
            }
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            book.write(response.getOutputStream());
        }
    }
}


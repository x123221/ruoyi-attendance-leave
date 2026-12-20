CREATE TABLE att_staff (
 user_id BIGINT PRIMARY KEY COMMENT '若依账号编号',
 staff_no VARCHAR(12) UNIQUE NOT NULL COMMENT '工号',
 team VARCHAR(32) NOT NULL COMMENT '业务组',
 quota INT NOT NULL DEFAULT 10 COMMENT '每年年假额度（自然日）',
 FOREIGN KEY (user_id) REFERENCES sys_user(user_id)
) COMMENT='员工档案';
CREATE TABLE att_clock (
 id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '打卡编号',
 staff_id BIGINT NOT NULL COMMENT '员工编号',
 work_day DATE NOT NULL COMMENT '考勤日期',
 time_in TIME NOT NULL COMMENT '上班时刻',
 time_out TIME COMMENT '下班时刻',
 UNIQUE(staff_id,work_day),
 FOREIGN KEY (staff_id) REFERENCES att_staff(user_id)
) COMMENT='每日考勤';
CREATE TABLE att_leave (
 id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '申请编号',
 staff_id BIGINT NOT NULL COMMENT '申请人编号',
 kind VARCHAR(8) NOT NULL COMMENT '年假、事假或病假',
 start_day DATE NOT NULL COMMENT '起始日',
 end_day DATE NOT NULL COMMENT '结束日（含）',
 reason VARCHAR(150) NOT NULL COMMENT '请假事由',
 state VARCHAR(8) NOT NULL DEFAULT '草稿' COMMENT '草稿、待审批、已通过、已驳回',
 INDEX(staff_id,state,start_day),
 FOREIGN KEY (staff_id) REFERENCES att_staff(user_id),
 CHECK(end_day>=start_day)
) COMMENT='请假申请';
CREATE TABLE att_review (
 leave_id BIGINT PRIMARY KEY COMMENT '申请编号',
 reviewer BIGINT NOT NULL COMMENT '审批人编号',
 opinion VARCHAR(150) NOT NULL COMMENT '审批意见',
 handled_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '处理时间',
 FOREIGN KEY (leave_id) REFERENCES att_leave(id),
 FOREIGN KEY (reviewer) REFERENCES att_staff(user_id)
) COMMENT='审批记录';

INSERT INTO sys_role(role_id,role_name,role_key,role_sort,status) VALUES
(81,'考勤员工','worker',3,'0'),(82,'考勤主管','leader',4,'0');
INSERT INTO sys_user(user_id,dept_id,user_name,nick_name,password,pwd_update_date,status)
SELECT 801,103,'lin','林晓',password,NOW(),'0' FROM sys_user WHERE user_id=2;
INSERT INTO sys_user(user_id,dept_id,user_name,nick_name,password,pwd_update_date,status)
SELECT 802,103,'zhou','周航',password,NOW(),'0' FROM sys_user WHERE user_id=2;
INSERT INTO sys_user_role VALUES(801,81),(802,82);
INSERT INTO att_staff VALUES(801,'RD-016','研发一组',10),(802,'RD-003','研发一组',15);
INSERT INTO sys_menu(menu_id,menu_name,parent_id,order_num,path,component,is_frame,menu_type,perms,icon) VALUES
(8100,'考勤中心',0,1,'attendance',NULL,1,'M','','date'),
(8101,'考勤打卡',8100,1,'clock','attendance/clock/index',1,'C','att:clock:list','time'),
(8102,'我的请假',8100,2,'leave','attendance/leave/index',1,'C','att:leave:list','edit'),
(8103,'请假审批',8100,3,'review','attendance/review/index',1,'C','att:review:list','list');
INSERT INTO sys_role_menu VALUES(81,8100),(81,8101),(81,8102),(82,8100),(82,8101),(82,8102),(82,8103);
INSERT INTO att_clock(staff_id,work_day,time_in,time_out)
SELECT 801,CURDATE()-INTERVAL n DAY,IF(n%4=0,'09:12','08:48'),IF(n%6=0,'17:40','18:05')
FROM (SELECT 1 n UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5 UNION SELECT 6 UNION SELECT 7 UNION SELECT 8 UNION SELECT 9 UNION SELECT 10 UNION SELECT 11 UNION SELECT 12) d;
INSERT INTO att_leave(staff_id,kind,start_day,end_day,reason,state) VALUES
(801,'年假',CURDATE()+INTERVAL 2 DAY,CURDATE()+INTERVAL 3 DAY,'返乡探亲，已交接本周测试任务','已通过'),
(801,'病假',CURDATE()+INTERVAL 4 DAY,CURDATE()+INTERVAL 4 DAY,'门诊复查','待审批'),
(801,'事假',CURDATE()+INTERVAL 5 DAY,CURDATE()+INTERVAL 5 DAY,'办理证件','草稿');
INSERT INTO att_review(leave_id,reviewer,opinion) VALUES(1,802,'交接清单已确认，同意。');

package com.examledger.notifications;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Database uniqueness makes notification creation safe across scheduler instances. */
@Service
public class LearningReminderWorker {
    private final JdbcTemplate jdbc;
    public LearningReminderWorker(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @Scheduled(fixedDelay=60000)
    @Transactional public void examinationReminders(){
        jdbc.update("""
            with queued as (
              insert into background_jobs(id,kind,deduplication_key,payload,status)
              select gen_random_uuid(),'EXAM_REMINDER','exam-reminder:'||v.id||':'||en.student_id,
                jsonb_build_object('user',en.student_id,'title',e.title),'COMPLETED'
              from examinations e join examination_versions v on v.examination_id=e.id
              join enrollments en on en.classroom_id=e.classroom_id and en.status='APPROVED'
              where e.status='PUBLISHED' and v.opens_at>now() and v.opens_at<=now()+interval '24 hours'
              on conflict(deduplication_key) do nothing returning payload
            ) insert into notifications(id,user_id,title,body)
              select gen_random_uuid(),(payload->>'user')::uuid,'Upcoming examination',
                'Your examination '||(payload->>'title')||' opens within 24 hours.' from queued
            """);
    }
    @Scheduled(cron="0 0 9 * * MON",zone="UTC")
    @Transactional public void weeklyReports(){
        jdbc.update("""
            with performance as (
              select a.student_id,count(*) as attempts,round(avg(r.percentage),2) as average
              from results r join attempts a on a.id=r.attempt_id
              where r.graded_at>=now()-interval '7 days' group by a.student_id
            ), queued as (
              insert into background_jobs(id,kind,deduplication_key,payload,status)
              select gen_random_uuid(),'WEEKLY_REPORT','weekly:'||student_id||':'||to_char(now(),'IYYY-IW'),
                jsonb_build_object('user',student_id,'attempts',attempts,'average',average),'COMPLETED'
              from performance on conflict(deduplication_key) do nothing returning payload
            ) insert into notifications(id,user_id,title,body)
              select gen_random_uuid(),(payload->>'user')::uuid,'Your weekly performance',
                'You completed '||(payload->>'attempts')||' attempts with an average score of '||(payload->>'average')||'%.' from queued
            """);
    }
}

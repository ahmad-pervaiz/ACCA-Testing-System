package com.examledger.examinations;

import com.examledger.identity.AccessPolicy;
import com.fasterxml.jackson.databind.*;
import java.math.*;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ExaminationService {
    private final JdbcTemplate jdbc;
    private final AccessPolicy access;
    private final ObjectMapper json;
    public ExaminationService(JdbcTemplate jdbc,AccessPolicy access,ObjectMapper json){this.jdbc=jdbc;this.access=access;this.json=json;}
    public record ImportRequest(UUID classroomId,JsonNode questions,JsonNode answers,Integer attemptLimit,String mode,Instant opensAt,Instant closesAt,Instant explanationsReleaseAt) {}
    public record SaveRequest(long revision,int currentPosition,Map<UUID,JsonNode> answers,Set<UUID> flagged) {}
    public record QuestionView(UUID id,int position,String prompt,String kind,BigDecimal marks,List<Map<String,Object>> options) {}
    public record AttemptView(UUID id,String title,String status,String serverTime,String deadlineAt,long revision,int currentPosition,List<QuestionView> questions,Map<UUID,JsonNode> answers,Set<UUID> flagged) {}
    public ExamImport.Exam preview(Authentication auth,ImportRequest request){access.teacher(auth);return ExamImport.parse(request.questions(),request.answers());}

    @Transactional
    public Map<String,UUID> create(Authentication auth,ImportRequest request){
        UUID teacher=access.teacher(auth);access.ownClassroom(request.classroomId(),teacher);
        ExamImport.Exam input=ExamImport.parse(request.questions(),request.answers());
        int limit=request.attemptLimit()==null?1:request.attemptLimit();
        if(limit<1||limit>100)throw bad("Attempt limit must be between 1 and 100");
        String mode=request.mode()==null?"EXAMINATION":request.mode();
        if(!Set.of("PRACTICE","EXAMINATION").contains(mode))throw bad("Invalid examination mode");
        if(request.opensAt()!=null&&request.closesAt()!=null&&!request.closesAt().isAfter(request.opensAt()))throw bad("Closing time must follow opening time");
        UUID bank=UUID.randomUUID(),exam=UUID.randomUUID(),version=UUID.randomUUID();
        jdbc.update("insert into question_banks(id,teacher_id,name) values (?,?,?)",bank,teacher,input.title().substring(0,Math.min(160,input.title().length())));
        jdbc.update("insert into examinations(id,teacher_id,classroom_id,title) values (?,?,?,?)",exam,teacher,request.classroomId(),input.title());
        jdbc.update("insert into examination_versions(id,examination_id,teacher_id,version,duration_seconds,pass_percentage,attempt_limit,mode,opens_at,closes_at,explanations_release_at) values (?,?,?,1,?,?,?,?,?,?,?)",version,exam,teacher,input.durationSeconds(),input.passPercentage(),limit,mode,stamp(request.opensAt()),stamp(request.closesAt()),stamp(request.explanationsReleaseAt()));
        int position=0;
        for(var q:input.questions()){
            UUID question=UUID.randomUUID(),qv=UUID.randomUUID();
            jdbc.update("insert into questions(id,teacher_id,bank_id) values (?,?,?)",question,teacher,bank);
            jdbc.update("insert into question_versions(id,question_id,teacher_id,version,kind,prompt,marks) values (?,?,?,1,?,?,?)",qv,question,teacher,q.kind(),q.prompt(),q.marks());
            int optionPosition=0;
            for(var option:new TreeMap<>(q.options()).entrySet())jdbc.update("insert into question_options(question_version_id,option_key,text,position) values (?,?,?,?)",qv,option.getKey(),option.getValue(),++optionPosition);
            jdbc.update("insert into answer_keys(question_version_id,answer,explanation,numeric_tolerance) values (?,cast(? as jsonb),?,?)",qv,q.answer().toString(),q.explanation(),q.tolerance());
            jdbc.update("insert into examination_version_questions(examination_version_id,question_version_id,teacher_id,position) values (?,?,?,?)",version,qv,teacher,++position);
        }
        audit(teacher,"EXAMINATION_IMPORTED",exam);return Map.of("id",exam,"versionId",version);
    }
    @Transactional
    public void publish(Authentication auth,UUID id){
        UUID teacher=access.teacher(auth);
        var exam=one("select * from examinations where id=? and teacher_id=? for update",id,teacher);
        access.ownClassroom((UUID)exam.get("classroom_id"),teacher);
        if(!exam.get("status").equals("DRAFT"))throw bad("Only draft examinations can be published");
        jdbc.update("update examination_versions set published_at=now() where examination_id=?",id);
        jdbc.update("update examinations set status='PUBLISHED' where id=?",id);audit(teacher,"EXAMINATION_PUBLISHED",id);
    }
    public List<Map<String,Object>> list(Authentication auth,boolean teacher){
        UUID user=teacher?access.teacher(auth):access.require(auth,"STUDENT");
        String filter=teacher?"e.teacher_id=?":"e.status='PUBLISHED' and c.archived=false and exists(select 1 from enrollments en where en.classroom_id=e.classroom_id and en.student_id=? and en.status='APPROVED')";
        return jdbc.queryForList("select e.id,e.title,e.status,c.name as classroom,v.id as version_id,v.duration_seconds,v.opens_at,v.closes_at,v.attempt_limit,v.mode from examinations e join classrooms c on c.id=e.classroom_id join examination_versions v on v.examination_id=e.id where "+filter+" order by e.created_at desc",user);
    }
    @Transactional
    public AttemptView begin(Authentication auth,UUID version){
        UUID student=access.require(auth,"STUDENT");
        var v=one("select v.*,e.classroom_id,e.status,c.archived from examination_versions v join examinations e on e.id=v.examination_id join classrooms c on c.id=e.classroom_id where v.id=? for update of e",version);
        membership(student,(UUID)v.get("classroom_id"));
        if(!v.get("status").equals("PUBLISHED")||Boolean.TRUE.equals(v.get("archived")))throw bad("Examination is unavailable");
        var existing=jdbc.queryForList("select id from attempts where student_id=? and examination_version_id=? and status='IN_PROGRESS'",student,version);
        if(!existing.isEmpty())return attempt(auth,(UUID)existing.getFirst().get("id"));
        Instant now=Instant.now(),open=instant(v.get("opens_at")),close=instant(v.get("closes_at"));
        if((open!=null&&now.isBefore(open))||(close!=null&&!now.isBefore(close)))throw bad("Examination is outside its scheduled window");
        int count=jdbc.queryForObject("select count(*) from attempts where student_id=? and examination_version_id=?",Integer.class,student,version);
        if(count>=((Number)v.get("attempt_limit")).intValue())throw bad("Attempt limit reached");
        Instant deadline=now.plusSeconds(((Number)v.get("duration_seconds")).longValue());
        if(close!=null&&close.isBefore(deadline))deadline=close;
        UUID id=UUID.randomUUID();
        jdbc.update("insert into attempts(id,student_id,examination_version_id,attempt_number,started_at,deadline_at) values (?,?,?,?,?,?)",id,student,version,count+1,stamp(now),stamp(deadline));
        jdbc.update("insert into responses(attempt_id,examination_version_id,question_version_id) select ?,examination_version_id,question_version_id from examination_version_questions where examination_version_id=?",id,version);
        audit(student,"ATTEMPT_STARTED",id);return attempt(auth,id);
    }
    @Transactional
    public AttemptView attempt(Authentication auth,UUID id){
        UUID student=access.require(auth,"STUDENT");var row=ownedAttempt(id,student);
        if(row.get("status").equals("IN_PROGRESS")&&!Instant.now().isBefore(instant(row.get("deadline_at")))){grade(row);row=ownedAttempt(id,student);}
        UUID version=(UUID)row.get("examination_version_id");
        List<QuestionView> questions=jdbc.query("select q.id,x.position,q.prompt,q.kind,q.marks from examination_version_questions x join question_versions q on q.id=x.question_version_id where x.examination_version_id=? order by x.position",(rs,n)->new QuestionView(rs.getObject("id",UUID.class),rs.getInt("position"),rs.getString("prompt"),rs.getString("kind"),rs.getBigDecimal("marks"),jdbc.queryForList("select option_key,text from question_options where question_version_id=? order by position",rs.getObject("id",UUID.class))),version);
        Map<UUID,JsonNode> answers=new LinkedHashMap<>();Set<UUID> flags=new HashSet<>();
        for(var response:jdbc.queryForList("select question_version_id,answer::text,flagged from responses where attempt_id=?",id)){
            UUID q=(UUID)response.get("question_version_id");if(response.get("answer")!=null)answers.put(q,read(response.get("answer")));if(Boolean.TRUE.equals(response.get("flagged")))flags.add(q);
        }
        return new AttemptView(id,(String)row.get("title"),(String)row.get("status"),Instant.now().toString(),instant(row.get("deadline_at")).toString(),((Number)row.get("revision")).longValue(),((Number)row.get("current_position")).intValue(),questions,answers,flags);
    }
    @Transactional
    public Map<String,Long> save(Authentication auth,UUID id,SaveRequest input){
        UUID student=access.require(auth,"STUDENT");var row=ownedAttempt(id,student);
        if(!row.get("status").equals("IN_PROGRESS")||!Instant.now().isBefore(instant(row.get("deadline_at"))))throw new ResponseStatusException(HttpStatus.CONFLICT,"This attempt is closed");
        long revision=((Number)row.get("revision")).longValue();
        if(input.revision()!=revision)throw new ResponseStatusException(HttpStatus.CONFLICT,"A newer response revision exists. Reload the attempt.");
        Set<UUID> allowed=new HashSet<>(jdbc.queryForList("select question_version_id from responses where attempt_id=?",UUID.class,id));
        if(input.answers()==null||input.flagged()==null||!allowed.containsAll(input.answers().keySet())||!allowed.containsAll(input.flagged())||input.currentPosition()<1||input.currentPosition()>allowed.size())throw bad("Invalid response or question position");
        for(UUID question:allowed){JsonNode answer=input.answers().get(question);if(answer!=null&&answer.toString().length()>10000)throw bad("Response is too long");jdbc.update("update responses set answer=cast(? as jsonb),flagged=?,updated_at=now() where attempt_id=? and question_version_id=?",answer==null?null:answer.toString(),input.flagged().contains(question),id,question);}
        jdbc.update("update attempts set revision=revision+1,current_position=? where id=?",input.currentPosition(),id);
        return Map.of("revision",revision+1);
    }
    @Transactional
    public Map<String,Object> submit(Authentication auth,UUID id){
        UUID student=access.require(auth,"STUDENT");grade(ownedAttempt(id,student));return result(auth,id);
    }
    @Transactional
    public void expireDue(){
        var rows=jdbc.queryForList("select * from attempts where status='IN_PROGRESS' and deadline_at<=now() order by deadline_at limit 100 for update skip locked");
        for(var row:rows)grade(row);
    }
    private void grade(Map<String,Object> attempt){
        if(attempt.get("status").equals("SUBMITTED"))return;
        UUID id=(UUID)attempt.get("id");BigDecimal earned=BigDecimal.ZERO,total=BigDecimal.ZERO;
        List<Map<String,Object>> grades=new ArrayList<>();
        for(var row:jdbc.queryForList("select r.question_version_id,r.answer::text as given,k.answer::text as expected,k.numeric_tolerance,q.kind,q.marks from responses r join question_versions q on q.id=r.question_version_id join answer_keys k on k.question_version_id=q.id where r.attempt_id=?",id)){
            BigDecimal marks=(BigDecimal)row.get("marks");total=total.add(marks);
            boolean correct=ObjectiveGrader.correct((String)row.get("kind"),row.get("given")==null?null:read(row.get("given")),read(row.get("expected")),(BigDecimal)row.get("numeric_tolerance"));
            BigDecimal award=correct?marks:BigDecimal.ZERO;earned=earned.add(award);
            grades.add(Map.of("question",row.get("question_version_id"),"marks",award,"correct",correct));
        }
        BigDecimal percentage=earned.multiply(new BigDecimal("100")).divide(total,2,RoundingMode.HALF_UP);
        BigDecimal pass=jdbc.queryForObject("select pass_percentage from examination_versions where id=?",BigDecimal.class,attempt.get("examination_version_id"));
        jdbc.update("insert into results(attempt_id,marks_obtained,total_marks,percentage,passed) values (?,?,?,?,?)",id,earned,total,percentage,percentage.compareTo(pass)>=0);
        for(var grade:grades)jdbc.update("insert into result_items(attempt_id,question_version_id,awarded_marks,correct) values (?,?,?,?)",id,grade.get("question"),grade.get("marks"),grade.get("correct"));
        jdbc.update("update attempts set status='SUBMITTED',submitted_at=now() where id=?",id);
        audit((UUID)attempt.get("student_id"),"ATTEMPT_SUBMITTED",id);
    }
    @Transactional(readOnly=true)
    public Map<String,Object> result(Authentication auth,UUID id){
        UUID student=access.require(auth,"STUDENT");
        var result=one("select r.*,e.title,v.mode,v.explanations_release_at from results r join attempts a on a.id=r.attempt_id join examination_versions v on v.id=a.examination_version_id join examinations e on e.id=v.examination_id where a.id=? and a.student_id=?",id,student);
        Instant release=instant(result.remove("explanations_release_at"));
        boolean allowed="PRACTICE".equals(result.remove("mode"))||(release!=null&&!Instant.now().isBefore(release));
        result.put("explanationsReleased",allowed);
        if(allowed){var review=jdbc.queryForList("select q.prompt,r.answer as response,k.answer,k.explanation,i.awarded_marks,i.correct from result_items i join responses r on r.attempt_id=i.attempt_id and r.question_version_id=i.question_version_id join question_versions q on q.id=i.question_version_id join answer_keys k on k.question_version_id=q.id where i.attempt_id=?",id);
            for(var item:review){if(item.get("response")!=null)item.put("response",read(item.get("response")));item.put("answer",read(item.get("answer")));}
            result.put("review",review);
        }
        return result;
    }
    public List<Map<String,Object>> history(Authentication auth){return jdbc.queryForList("select a.id,a.status,a.started_at,e.title,r.percentage,r.passed from attempts a join examination_versions v on v.id=a.examination_version_id join examinations e on e.id=v.examination_id left join results r on r.attempt_id=a.id where a.student_id=? order by a.started_at desc",access.require(auth,"STUDENT"));}
    private Map<String,Object> ownedAttempt(UUID id,UUID student){
        var row=one("select a.*,e.title,e.classroom_id from attempts a join examination_versions v on v.id=a.examination_version_id join examinations e on e.id=v.examination_id where a.id=? and a.student_id=? for update of a",id,student);
        membership(student,(UUID)row.get("classroom_id"));return row;
    }
    private void membership(UUID student,UUID classroom){if(!Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from enrollments where classroom_id=? and student_id=? and status='APPROVED')",Boolean.class,classroom,student)))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Approved classroom membership is required");}
    private Map<String,Object> one(String sql,Object...args){var rows=jdbc.queryForList(sql,args);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);return rows.getFirst();}
    private JsonNode read(Object text){try{return json.readTree(text.toString());}catch(Exception e){throw new IllegalStateException("Invalid stored JSON",e);}}
    private static Timestamp stamp(Instant value){return value==null?null:Timestamp.from(value);}
    private static Instant instant(Object value){return value==null?null:((Timestamp)value).toInstant();}
    private static ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
    private void audit(UUID actor,String action,UUID entity){jdbc.update("insert into audit_logs(id,actor_id,action,entity_type,entity_id) values (?,?,?,'examination',?)",UUID.randomUUID(),actor,action,entity);}
}

package io.prouzal.assessment.application;

import io.prouzal.assessment.api.dto.*;
import io.prouzal.assessment.application.port.CurrentLearner;
import io.prouzal.assessment.application.port.PublishedCourseLookup;
import io.prouzal.assessment.application.port.EnrollmentAccess;
import io.prouzal.assessment.domain.model.*;
import io.prouzal.assessment.infrastructure.persistence.entity.*;
import io.prouzal.assessment.infrastructure.persistence.repository.*;
import io.prouzal.assessment.infrastructure.persistence.specification.AssessmentSpecifications;
import io.prouzal.kernel.outbox.OutboxService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AssessmentService {
 private static final Set<String> ASSESSMENT_SORTS=Set.of("title","status","createdAt","updatedAt","courseId");
 private static final Set<String> QUESTION_SORTS=Set.of("order","prompt","points","createdAt","updatedAt");
 private static final Set<String> ATTEMPT_SORTS=Set.of("startedAt","submittedAt","status","scorePercent");
 private final AssessmentRepository assessments; private final AssessmentQuestionRepository questions; private final AssessmentOptionRepository options; private final AssessmentAttemptRepository attempts; private final AssessmentAnswerRepository answers; private final CurrentLearner learner; private final PublishedCourseLookup courses; private final EnrollmentAccess enrollments; private final Clock clock; private final OutboxService outbox;
 @Autowired public AssessmentService(AssessmentRepository a,AssessmentQuestionRepository q,AssessmentOptionRepository o,AssessmentAttemptRepository t,AssessmentAnswerRepository an,CurrentLearner l,PublishedCourseLookup c,EnrollmentAccess enrollments,OutboxService outbox){this(a,q,o,t,an,l,c,enrollments,Clock.systemUTC(),outbox);}
 AssessmentService(AssessmentRepository a,AssessmentQuestionRepository q,AssessmentOptionRepository o,AssessmentAttemptRepository t,AssessmentAnswerRepository an,CurrentLearner l,PublishedCourseLookup c,EnrollmentAccess enrollments,Clock clock){this(a,q,o,t,an,l,c,enrollments,clock,null);}
 AssessmentService(AssessmentRepository a,AssessmentQuestionRepository q,AssessmentOptionRepository o,AssessmentAttemptRepository t,AssessmentAnswerRepository an,CurrentLearner l,PublishedCourseLookup c,EnrollmentAccess enrollments,Clock clock,OutboxService outbox){assessments=a;questions=q;options=o;attempts=t;answers=an;learner=l;courses=c;this.enrollments=enrollments;this.clock=clock;this.outbox=outbox;}

 /**
  * Course-level assessment outcomes for administrators. Assessment owns the attempt
  * selection, scoring and aggregation; no learner identifier is returned.
  */
 @Transactional(readOnly=true)
 public List<CourseAssessmentPerformanceSummary> coursePerformanceSummaries(java.time.Instant from, java.time.Instant to) {
  if (from == null || to == null || !from.isBefore(to)) {
   throw new IllegalArgumentException("The from instant must be before the to instant");
  }
  return attempts.summarizeCoursePerformance(from, to).stream().map(row -> {
   long count = row.getBestAttemptCount();
   long passed = row.getPassedAttemptCount();
   java.math.BigDecimal passRate = count == 0 ? null
     : java.math.BigDecimal.valueOf(passed).multiply(java.math.BigDecimal.valueOf(100))
       .divide(java.math.BigDecimal.valueOf(count), 2, java.math.RoundingMode.HALF_UP);
   return new CourseAssessmentPerformanceSummary(row.getCourseId(), row.getAssessmentCount(),
     count, passed, row.getAverageScorePercent() == null ? null
       : row.getAverageScorePercent().setScale(2, java.math.RoundingMode.HALF_UP), passRate);
  }).toList();
 }


 /**
  * Offering-level assessment outcome aggregates. Best attempt selection is partitioned
  * by offering, learner and assessment inside the Assessment-owned repository query.
  */
 @Transactional(readOnly=true)
 public List<OfferingAssessmentPerformanceSummary> offeringPerformanceSummaries(java.time.Instant from, java.time.Instant to) {
  if (from == null || to == null || !from.isBefore(to)) {
   throw new IllegalArgumentException("The from instant must be before the to instant");
  }
  return attempts.summarizeOfferingPerformance(from,to).stream().map(row -> {
   long count=row.getBestAttemptCount();
   long passed=row.getPassedAttemptCount();
   java.math.BigDecimal passRate=count==0?null:java.math.BigDecimal.valueOf(passed)
     .multiply(java.math.BigDecimal.valueOf(100)).divide(java.math.BigDecimal.valueOf(count),2,java.math.RoundingMode.HALF_UP);
   return new OfferingAssessmentPerformanceSummary(row.getOfferingId(),row.getAssessmentCount(),
     row.getParticipantCount(),count,passed,
     row.getAverageScorePercent()==null?null:row.getAverageScorePercent().setScale(2,java.math.RoundingMode.HALF_UP),passRate);
  }).toList();
 }

 /**
  * Returns best submitted assessment results grouped by course for a learner.
  * Best attempt selection is owned by Assessment: highest percentage, then latest
  * submission timestamp, then stable attempt ID.
  */
 @Transactional(readOnly=true)
 public List<LearnerGradeSummary> learnerGradeSummaries(String learnerSubject) {
  if (learnerSubject == null || learnerSubject.isBlank()) {
   throw new IllegalArgumentException("Learner subject is required");
  }
  var submitted = attempts.findAllByLearnerSubjectAndStatus(learnerSubject, AttemptStatus.SUBMITTED);
  if (submitted.isEmpty()) return List.of();

  Map<String, AssessmentAttemptEntity> bestByAssessment = new HashMap<>();
  for (var attempt : submitted) {
   bestByAssessment.merge(attempt.getAssessmentId(), attempt, (left, right) -> {
    int score = Integer.compare(left.getScorePercent(), right.getScorePercent());
    if (score != 0) return score > 0 ? left : right;
    int submittedAt = Comparator.nullsFirst(Comparator.<java.time.Instant>naturalOrder())
      .compare(left.getSubmittedAt(), right.getSubmittedAt());
    if (submittedAt != 0) return submittedAt > 0 ? left : right;
    return left.getId().compareTo(right.getId()) >= 0 ? left : right;
   });
  }

  Map<String, String> courseByAssessment = new HashMap<>();
  for (var assessment : assessments.findAllById(bestByAssessment.keySet())) {
   courseByAssessment.put(assessment.getId(), assessment.getCourseId());
  }
  Map<String, long[]> totalsByCourse = new LinkedHashMap<>();
  for (var entry : bestByAssessment.entrySet()) {
   String courseId = courseByAssessment.get(entry.getKey());
   if (courseId == null) continue;
   var attempt = entry.getValue();
   long[] totals = totalsByCourse.computeIfAbsent(courseId, ignored -> new long[3]);
   totals[0]++;
   totals[1] += attempt.getEarnedPoints();
   totals[2] += attempt.getTotalPoints();
  }
  return totalsByCourse.entrySet().stream().map(entry -> {
   long[] totals = entry.getValue();
   java.math.BigDecimal percentage = totals[2] > 0
     ? java.math.BigDecimal.valueOf(totals[1]).multiply(java.math.BigDecimal.valueOf(100))
       .divide(java.math.BigDecimal.valueOf(totals[2]), 2, java.math.RoundingMode.HALF_UP)
     : null;
   return new LearnerGradeSummary(entry.getKey(), totals[0], totals[1], totals[2], percentage);
  }).toList();
 }

 /**
  * Assessment-owned grade aggregates for a bounded, already-authorized teacher roster.
  * The caller supplies only learner and course IDs it has independently authorized.
  */
 @Transactional(readOnly=true)
 public List<TeacherAssessmentGradeSummary> teacherGradeSummaries(List<String> learnerSubjects, List<String> courseIds) {
  if (learnerSubjects == null || learnerSubjects.isEmpty() || courseIds == null || courseIds.isEmpty()) return List.of();
  if (learnerSubjects.size() > 500 || courseIds.size() > 500) throw new IllegalArgumentException("Roster or course scope is too large");
  if (learnerSubjects.stream().anyMatch(s -> s == null || s.isBlank())
      || courseIds.stream().anyMatch(s -> s == null || s.isBlank())) throw new IllegalArgumentException("Invalid scope");

  var submitted = attempts.findTeacherGradeAttempts(learnerSubjects, AttemptStatus.SUBMITTED, courseIds);
  if (submitted.isEmpty()) return List.of();
  Map<String, AssessmentAttemptEntity> bestByLearnerAssessment = new HashMap<>();
  for (var attempt : submitted) {
   String key = attempt.getLearnerSubject() + "\u0000" + attempt.getAssessmentId();
   bestByLearnerAssessment.merge(key, attempt, (left, right) -> {
    int score = Integer.compare(left.getScorePercent(), right.getScorePercent());
    if (score != 0) return score > 0 ? left : right;
    int submittedAt = Comparator.nullsFirst(Comparator.<java.time.Instant>naturalOrder())
      .compare(left.getSubmittedAt(), right.getSubmittedAt());
    if (submittedAt != 0) return submittedAt > 0 ? left : right;
    return left.getId().compareTo(right.getId()) >= 0 ? left : right;
   });
  }
  var assessmentIds = bestByLearnerAssessment.values().stream()
    .map(AssessmentAttemptEntity::getAssessmentId).collect(java.util.stream.Collectors.toSet());
  Map<String, String> courseByAssessment = new HashMap<>();
  for (var assessment : assessments.findAllById(assessmentIds)) {
   if (courseIds.contains(assessment.getCourseId())) courseByAssessment.put(assessment.getId(), assessment.getCourseId());
  }
  Map<String, long[]> totals = new LinkedHashMap<>();
  for (var attempt : bestByLearnerAssessment.values()) {
   String courseId = courseByAssessment.get(attempt.getAssessmentId());
   if (courseId == null) continue;
   String key = attempt.getLearnerSubject() + "\u0000" + courseId;
   long[] values = totals.computeIfAbsent(key, ignored -> new long[]{0,0,0});
   values[0]++; values[1] += attempt.getEarnedPoints(); values[2] += attempt.getTotalPoints();
  }
  return totals.entrySet().stream().map(entry -> {
   String[] key = entry.getKey().split("\u0000", 2);
   long[] values = entry.getValue();
   java.math.BigDecimal percentage = values[2] > 0
     ? java.math.BigDecimal.valueOf(values[1]).multiply(java.math.BigDecimal.valueOf(100))
       .divide(java.math.BigDecimal.valueOf(values[2]), 2, java.math.RoundingMode.HALF_UP) : null;
   return new TeacherAssessmentGradeSummary(key[0], key[1], values[0], values[1], values[2], percentage);
  }).toList();
 }

 @Transactional(readOnly=true) public AssessmentPageResponse search(String q,AssessmentStatus status,int page,int size,String sort,Sort.Direction direction){validatePage(page,size);if(!ASSESSMENT_SORTS.contains(sort))bad("Unsupported sort field");var p=assessments.findAll(AssessmentSpecifications.matching(q).and(AssessmentSpecifications.hasStatus(status)),PageRequest.of(page,size,Sort.by(direction,sort).and(Sort.by("id"))));return new AssessmentPageResponse(p.getContent().stream().map(this::assessmentResponse).toList(),p.getNumber(),p.getSize(),p.getTotalElements(),p.getTotalPages());}
 @Transactional(readOnly=true) public AssessmentResponse get(String id){return assessmentResponse(assessment(id));}
 @Transactional public AssessmentResponse create(String courseId,AssessmentRequest r){if(!courses.isPublished(courseId))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Published course not found");var e=assessments.save(new AssessmentEntity(courseId,r.title().trim(),normalize(r.description()),r.passingScorePercent(),r.maxAttempts(),r.durationMinutes(),clock.instant()));recordEvent("ASSESSMENT",e.getId(),"assessment.created");return assessmentResponse(e);}
 @Transactional public AssessmentResponse update(String id,AssessmentRequest r){var e=assessment(id);try{e.update(r.title().trim(),normalize(r.description()),r.passingScorePercent(),r.maxAttempts(),r.durationMinutes(),clock.instant());}catch(IllegalStateException|IllegalArgumentException ex){throw conflict(ex.getMessage());}return assessmentResponse(assessments.save(e));}
 @Transactional public AssessmentResponse publish(String id){var e=assessment(id);if(!courses.isPublished(e.getCourseId()))throw notFound("Published course not found");var qs=questions.findAllByAssessmentIdOrderByOrderAsc(id);if(qs.isEmpty())bad("An assessment needs at least one question");for(var q:qs)validateQuestionOptions(q,options.findAllByQuestionIdOrderByOrderAsc(q.getId()));try{e.publish(clock.instant());}catch(IllegalStateException ex){throw conflict(ex.getMessage());}assessments.save(e);recordEvent("ASSESSMENT",e.getId(),"assessment.published");return assessmentResponse(e);}
 @Transactional public void archive(String id){var e=assessment(id);e.archive(clock.instant());assessments.save(e);recordEvent("ASSESSMENT",e.getId(),"assessment.archived");}

 @Transactional(readOnly=true) public QuestionPageResponse questions(String assessmentId,int page,int size,String sort,Sort.Direction direction){assessment(assessmentId);validatePage(page,size);if(!QUESTION_SORTS.contains(sort))bad("Unsupported question sort field");var p=questions.findAllByAssessmentId(assessmentId,PageRequest.of(page,size,Sort.by(direction,sort).and(Sort.by("id"))));return new QuestionPageResponse(p.getContent().stream().map(this::questionResponse).toList(),p.getNumber(),p.getSize(),p.getTotalElements(),p.getTotalPages());}
 @Transactional public QuestionResponse createQuestion(String assessmentId,QuestionRequest r){var a=assessment(assessmentId);ensureDraft(a);validateQuestionRequest(r);if(questions.existsByAssessmentIdAndOrder(assessmentId,r.order()))throw conflict("Question order already exists");try{var q=questions.save(new AssessmentQuestionEntity(assessmentId,r.prompt().trim(),r.type(),r.points(),r.order(),clock.instant()));options.saveAll(r.options().stream().map(o->new AssessmentOptionEntity(q.getId(),o.text().trim(),o.correct(),o.order())).toList());return questionResponse(q);}catch(DataIntegrityViolationException ex){throw conflict("Question or option order already exists");}}
 @Transactional public QuestionResponse updateQuestion(String assessmentId,String questionId,QuestionRequest r){var a=assessment(assessmentId);ensureDraft(a);var q=questions.findByIdAndAssessmentId(questionId,assessmentId).orElseThrow(()->notFound("Question not found"));validateQuestionRequest(r);if(questions.existsByAssessmentIdAndOrderAndIdNot(assessmentId,r.order(),questionId))throw conflict("Question order already exists");try{q.update(r.prompt().trim(),r.type(),r.points(),r.order(),clock.instant());options.deleteAllByQuestionId(questionId);options.saveAll(r.options().stream().map(o->new AssessmentOptionEntity(questionId,o.text().trim(),o.correct(),o.order())).toList());return questionResponse(questions.save(q));}catch(DataIntegrityViolationException ex){throw conflict("Question or option order already exists");}}
 @Transactional public void deleteQuestion(String assessmentId,String questionId){ensureDraft(assessment(assessmentId));var q=questions.findByIdAndAssessmentId(questionId,assessmentId).orElseThrow(()->notFound("Question not found"));options.deleteAllByQuestionId(questionId);questions.delete(q);}

 @Transactional(readOnly=true) public LearnerQuestionPageResponse learnerQuestions(String assessmentId,int page,int size){var a=publishedAssessment(assessmentId);requireEnrollment(requireLearner(),a.getCourseId());validatePage(page,size);var p=questions.findAllByAssessmentId(assessmentId,PageRequest.of(page,size,Sort.by("order").ascending().and(Sort.by("id"))));var rows=p.getContent().stream().map(q->new LearnerQuestionResponse(q.getId(),q.getPrompt(),q.getType(),q.getPoints(),q.getOrder(),options.findAllByQuestionIdOrderByOrderAsc(q.getId()).stream().map(o->new LearnerOptionResponse(o.getId(),o.getText(),o.getOrder())).toList())).toList();return new LearnerQuestionPageResponse(rows,p.getNumber(),p.getSize(),p.getTotalElements(),p.getTotalPages());}
 @Transactional(readOnly=true) public AssessmentPageResponse publishedForCourse(String courseId,int page,int size){if(!courses.isPublished(courseId))throw notFound("Published course not found");validatePage(page,size);var p=assessments.findAllByCourseIdAndStatus(courseId,AssessmentStatus.PUBLISHED,PageRequest.of(page,size,Sort.by("title").ascending().and(Sort.by("id"))));return new AssessmentPageResponse(p.getContent().stream().map(this::assessmentResponse).toList(),p.getNumber(),p.getSize(),p.getTotalElements(),p.getTotalPages());}

 @Transactional public AttemptResponse startAttempt(String assessmentId){return startAttempt(assessmentId,null);}
 @Transactional public AttemptResponse startAttempt(String assessmentId,String requestedOfferingId){
  String subject=requireLearner();
  var a=assessments.findByIdForUpdate(assessmentId).orElseThrow(()->notFound("Assessment not found"));
  if(a.getStatus()!=AssessmentStatus.PUBLISHED||!courses.isPublished(a.getCourseId()))throw notFound("Published assessment not found");
  String offeringId=normalizeOfferingId(requestedOfferingId);
  if(offeringId==null){
   requireEnrollment(subject,a.getCourseId());
   offeringId=enrollments.offeringId(subject,a.getCourseId()).orElse(null);
  }else if(!enrollments.canAccess(subject,a.getCourseId(),offeringId)){
   throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Enrollment in the selected classroom offering is required");
  }
  long used=attempts.countByLearnerSubjectAndAssessmentId(subject,assessmentId);
  if(a.getMaxAttempts()>0&&used>=a.getMaxAttempts())throw conflict("Maximum attempts reached");
  if(questions.countByAssessmentId(assessmentId)==0)bad("Assessment has no questions");
  Instant startedAt=clock.instant(); Instant expiresAt=a.getDurationMinutes()>0?startedAt.plusSeconds(a.getDurationMinutes()*60L):null;
  var created=attempts.save(new AssessmentAttemptEntity(assessmentId,subject,offeringId,startedAt,expiresAt));
  recordEvent("ASSESSMENT_ATTEMPT",created.getId(),"assessment.attempt.started");
  return attemptResponse(created);
 }
 @Transactional public AttemptResponse answer(String attemptId,String questionId,AnswerRequest r){var attempt=ownedAttempt(attemptId);if(finalizeExpiredAttempt(attempt))return attemptResponse(attempt);if(attempt.getStatus()!=AttemptStatus.IN_PROGRESS)throw conflict("Attempt has already been submitted");var q=questions.findByIdAndAssessmentId(questionId,attempt.getAssessmentId()).orElseThrow(()->notFound("Question not found in this assessment"));Set<String> selected=r.selectedOptionIds()==null?Set.of():r.selectedOptionIds();String text=normalize(r.textAnswer());if(q.getType()==QuestionType.ESSAY){if(!selected.isEmpty())bad("Essay answers cannot contain option IDs");if(text==null)bad("Essay answer text is required");}else{if(text!=null)bad("Objective answers cannot contain text");var available=options.findAllByQuestionIdOrderByOrderAsc(questionId).stream().map(AssessmentOptionEntity::getId).collect(Collectors.toSet());if(selected.isEmpty()||!available.containsAll(selected))bad("Selected option does not belong to this question");if(q.getType()!=QuestionType.MULTIPLE_CHOICE&&selected.size()!=1)bad("This question requires exactly one option");}var existing=answers.findByAttemptIdAndQuestionId(attemptId,questionId);var saved=existing.map(x->{x.update(selected,text,clock.instant());return x;}).orElseGet(()->new AssessmentAnswerEntity(attemptId,questionId,selected,text,clock.instant()));answers.save(saved);return attemptResponse(attempt);}
 @Transactional public AttemptResponse submit(String attemptId){var attempt=ownedAttempt(attemptId);if(finalizeExpiredAttempt(attempt))return attemptResponse(attempt);if(attempt.getStatus()==AttemptStatus.SUBMITTED||attempt.getStatus()==AttemptStatus.AWAITING_REVIEW)return attemptResponse(attempt);var qs=questions.findAllByAssessmentIdOrderByOrderAsc(attempt.getAssessmentId());int total=0,earned=0;boolean manual=false;for(var q:qs){total+=q.getPoints();if(q.getType()==QuestionType.ESSAY){manual=true;continue;}Set<String> correct=options.findAllByQuestionIdOrderByOrderAsc(q.getId()).stream().filter(AssessmentOptionEntity::isCorrect).map(AssessmentOptionEntity::getId).collect(Collectors.toSet());Set<String> selected=answers.findByAttemptIdAndQuestionId(attemptId,q.getId()).map(AssessmentAnswerEntity::getSelectedOptionIds).orElse(Set.of());if(!correct.isEmpty()&&selected.equals(correct))earned+=q.getPoints();}if(total<=0)bad("Assessment has no scorable points");if(manual){attempt.awaitReview(earned,total,clock.instant());attempts.save(attempt);recordEvent("ASSESSMENT_ATTEMPT",attempt.getId(),"assessment.attempt.awaiting_review");return attemptResponse(attempt);}var a=assessment(attempt.getAssessmentId());int percent=(int)Math.round(earned*100.0/total);attempt.submit(earned,total,percent,percent>=a.getPassingScorePercent(),clock.instant());attempts.save(attempt);recordEvent("ASSESSMENT_ATTEMPT",attempt.getId(),"assessment.attempt.submitted");return attemptResponse(attempt);}
 @Transactional public AttemptResponse gradeAttempt(String attemptId,GradeAttemptRequest request){var attempt=attempts.findById(attemptId).orElseThrow(()->notFound("Attempt not found"));if(attempt.getStatus()!=AttemptStatus.AWAITING_REVIEW)throw conflict("Attempt is not awaiting manual review");var qs=questions.findAllByAssessmentIdOrderByOrderAsc(attempt.getAssessmentId()).stream().filter(q->q.getType()==QuestionType.ESSAY).toList();Map<String,EssayGradeRequest> grades=new HashMap<>();for(var grade:request.grades()){if(grades.putIfAbsent(grade.questionId(),grade)!=null)bad("Duplicate essay grade");}Set<String> essayIds=qs.stream().map(AssessmentQuestionEntity::getId).collect(Collectors.toSet());if(!grades.keySet().equals(essayIds))bad("Every essay question must be graded exactly once");int earned=attempt.getEarnedPoints();for(var q:qs){var grade=grades.get(q.getId());if(grade.awardedPoints()<0||grade.awardedPoints()>q.getPoints())bad("Awarded points must be within the question maximum");var answer=answers.findByAttemptIdAndQuestionId(attemptId,q.getId()).orElseGet(()->new AssessmentAnswerEntity(attemptId,q.getId(),Set.of(),null,clock.instant()));answer.grade(grade.awardedPoints(),normalize(grade.feedback()),clock.instant());answers.save(answer);earned+=grade.awardedPoints();}var a=assessment(attempt.getAssessmentId());int percent=(int)Math.round(earned*100.0/attempt.getTotalPoints());attempt.submit(earned,attempt.getTotalPoints(),percent,percent>=a.getPassingScorePercent(),clock.instant());attempts.save(attempt);recordEvent("ASSESSMENT_ATTEMPT",attempt.getId(),"assessment.attempt.manually_graded");return attemptResponse(attempt);}
 @Transactional(readOnly=true) public AttemptReviewResponse teacherReviewAttempt(String id){var attempt=attempts.findById(id).orElseThrow(()->notFound("Attempt not found"));if(attempt.getStatus()!=AttemptStatus.AWAITING_REVIEW&&attempt.getStatus()!=AttemptStatus.SUBMITTED)throw conflict("Attempt is not available for review");return reviewResponse(attempt);}
 @Transactional public AttemptReviewResponse learnerReviewAttempt(String id){var attempt=ownedAttempt(id);if(attempt.getStatus()!=AttemptStatus.SUBMITTED)throw conflict("Attempt review is not available yet");return reviewResponse(attempt);}
 private AttemptReviewResponse reviewResponse(AssessmentAttemptEntity attempt){var items=questions.findAllByAssessmentIdOrderByOrderAsc(attempt.getAssessmentId()).stream().filter(q->q.getType()==QuestionType.ESSAY).map(q->{var answer=answers.findByAttemptIdAndQuestionId(attempt.getId(),q.getId()).orElse(null);return new EssayAnswerReview(q.getId(),q.getPrompt(),q.getPoints(),answer==null?null:answer.getTextAnswer(),answer==null?null:answer.getManualScore(),answer==null?null:answer.getTeacherFeedback());}).toList();return new AttemptReviewResponse(attempt.getId(),attempt.getAssessmentId(),attempt.getStatus(),attempt.getEarnedPoints(),attempt.getTotalPoints(),attempt.getScorePercent(),attempt.getPassed(),items);}
 @Transactional public AttemptResponse getAttempt(String id){var attempt=ownedAttempt(id);finalizeExpiredAttempt(attempt);return attemptResponse(attempt);}
 @Transactional public AttemptPageResponse myAttempts(int page,int size,String sort,Sort.Direction direction){validatePage(page,size);if(!ATTEMPT_SORTS.contains(sort))bad("Unsupported attempt sort field");var p=attempts.findAllByLearnerSubject(requireLearner(),PageRequest.of(page,size,Sort.by(direction,sort).and(Sort.by("id"))));return new AttemptPageResponse(p.getContent().stream().map(a->{var owned=ownedAttempt(a.getId());finalizeExpiredAttempt(owned);return attemptResponse(owned);}).toList(),p.getNumber(),p.getSize(),p.getTotalElements(),p.getTotalPages());}

 @Transactional public int finalizeExpiredAttempts(){
  var expired=attempts.findTop100ByStatusAndExpiresAtLessThanEqualOrderByExpiresAtAsc(AttemptStatus.IN_PROGRESS.name(),clock.instant());
  int finalized=0;
  for(var attempt:expired)if(finalizeExpiredAttempt(attempt))finalized++;
  return finalized;
 }

 private boolean finalizeExpiredAttempt(AssessmentAttemptEntity attempt){
  Instant deadline=attempt.getExpiresAt();
  if(attempt.getStatus()!=AttemptStatus.IN_PROGRESS||deadline==null||clock.instant().isBefore(deadline))return false;
  var qs=questions.findAllByAssessmentIdOrderByOrderAsc(attempt.getAssessmentId());
  int total=0,earned=0;boolean manual=false;
  for(var q:qs){
   total+=q.getPoints();
   if(q.getType()==QuestionType.ESSAY){manual=true;continue;}
   Set<String> correct=options.findAllByQuestionIdOrderByOrderAsc(q.getId()).stream().filter(AssessmentOptionEntity::isCorrect).map(AssessmentOptionEntity::getId).collect(Collectors.toSet());
   Set<String> selected=answers.findByAttemptIdAndQuestionId(attempt.getId(),q.getId()).map(AssessmentAnswerEntity::getSelectedOptionIds).orElse(Set.of());
   if(!correct.isEmpty()&&selected.equals(correct))earned+=q.getPoints();
  }
  if(total<=0)bad("Assessment has no scorable points");
  Instant now=clock.instant();
  if(manual)attempt.awaitReview(earned,total,now);
  else {var a=assessment(attempt.getAssessmentId());int percent=(int)Math.round(earned*100.0/total);attempt.submit(earned,total,percent,percent>=a.getPassingScorePercent(),now);}
  attempt.markTimedOut();attempts.save(attempt);
  recordEvent("ASSESSMENT_ATTEMPT",attempt.getId(),"assessment.attempt.timed_out");
  return true;
 }
 private void recordEvent(String aggregateType,String aggregateId,String eventType){if(outbox!=null)outbox.append(aggregateType,aggregateId,eventType,"{\"aggregateId\":\""+aggregateId+"\"}");}
 private void validateQuestionRequest(QuestionRequest r){if(r.points()<=0||r.order()<=0)bad("Questions require positive points and order");if(r.type()==QuestionType.ESSAY){if(r.options()==null||!r.options().isEmpty())bad("Essay questions must not define answer options");return;}if(r.options()==null||r.options().size()<2)bad("Objective questions require at least two options");long correct=r.options().stream().filter(OptionRequest::correct).count();if(correct==0)bad("At least one correct option is required");if(r.type()!=QuestionType.MULTIPLE_CHOICE&&correct!=1)bad("Single-answer questions must have exactly one correct option");if(r.type()==QuestionType.TRUE_FALSE&&r.options().size()!=2)bad("True/false questions require exactly two options");if(r.options().stream().anyMatch(o->o.order()<=0))bad("Option order must be positive");if(r.options().stream().map(OptionRequest::order).distinct().count()!=r.options().size())bad("Option order must be unique");}
 private void validateQuestionOptions(AssessmentQuestionEntity q,List<AssessmentOptionEntity> os){if(q.getType()==QuestionType.ESSAY){if(!os.isEmpty())bad("Essay questions must not define answer options");return;}long correct=os.stream().filter(AssessmentOptionEntity::isCorrect).count();if(os.size()<2||correct==0||(q.getType()!=QuestionType.MULTIPLE_CHOICE&&correct!=1)||(q.getType()==QuestionType.TRUE_FALSE&&os.size()!=2))bad("Question options are invalid");}
 private AssessmentEntity publishedAssessment(String id){var a=assessment(id);if(a.getStatus()!=AssessmentStatus.PUBLISHED||!courses.isPublished(a.getCourseId()))throw notFound("Published assessment not found");return a;}
 private AssessmentEntity assessment(String id){return assessments.findById(id).orElseThrow(()->notFound("Assessment not found"));}
 private void ensureDraft(AssessmentEntity a){try{a.ensureDraft();}catch(IllegalStateException ex){throw conflict(ex.getMessage());}}
 private AssessmentAttemptEntity ownedAttempt(String id){return attempts.findByIdAndLearnerSubject(id,requireLearner()).orElseThrow(()->notFound("Attempt not found"));}
 private String requireLearner(){String s=learner.subject();if(s==null||s.isBlank())throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Learner identity is missing");return s;}
 private void requireEnrollment(String subject,String courseId){if(!enrollments.canAccess(subject,courseId))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Course enrollment required");}
 private AssessmentResponse assessmentResponse(AssessmentEntity e){return new AssessmentResponse(e.getId(),e.getCourseId(),e.getTitle(),e.getDescription(),e.getPassingScorePercent(),e.getMaxAttempts(),e.getDurationMinutes(),e.getStatus(),e.getCreatedAt(),e.getUpdatedAt(),e.getVersion());}
 private QuestionResponse questionResponse(AssessmentQuestionEntity q){return new QuestionResponse(q.getId(),q.getAssessmentId(),q.getPrompt(),q.getType(),q.getPoints(),q.getOrder(),options.findAllByQuestionIdOrderByOrderAsc(q.getId()).stream().map(o->new OptionResponse(o.getId(),o.getText(),o.isCorrect(),o.getOrder())).toList(),q.getVersion());}
 private AttemptResponse attemptResponse(AssessmentAttemptEntity a){return new AttemptResponse(a.getId(),a.getAssessmentId(),a.getStatus(),a.getStartedAt(),a.getExpiresAt(),a.getSubmittedAt(),a.isTimedOut(),a.getEarnedPoints(),a.getTotalPoints(),a.getScorePercent(),a.getPassed(),a.getVersion());}
 private void validatePage(int page,int size){if(page<0||size<1||size>100)bad("page must be >= 0 and size between 1 and 100");}
 private void bad(String message){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
 private ResponseStatusException conflict(String message){return new ResponseStatusException(HttpStatus.CONFLICT,message);}
 private ResponseStatusException notFound(String message){return new ResponseStatusException(HttpStatus.NOT_FOUND,message);}
 private String normalizeOfferingId(String value){
  if(value==null||value.isBlank())return null;
  String normalized=value.trim();
  try{java.util.UUID.fromString(normalized);}catch(IllegalArgumentException ex){bad("Invalid classroom offering ID");}
  return normalized;
 }
 private String normalize(String s){return s==null||s.isBlank()?null:s.trim();}
}

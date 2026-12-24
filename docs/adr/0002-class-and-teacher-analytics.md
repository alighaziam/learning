# ADR 0002: Safe class and teacher analytics

- Status: Accepted
- Date: 2026-12-24
- Decision owners: Learning platform

## Context

The admin analytics dashboard currently reports course-level enrollment, progress activity, assessment outcomes, manual attendance, and online-class participation. A follow-up request is to compare classrooms and report on teacher performance.

A classroom comparison is only meaningful when each numerator and denominator refers to the same classroom population and period. A teacher report must distinguish workload and recorded operational activity from teaching quality or learner outcomes that cannot be attributed reliably.

## Findings in the current data model

### Classroom identity is not consistently carried through learning outcomes

- `SCHOOL_CLASSROOMS` identifies a classroom and academic year.
- `SCHOOL_CLASSROOM_MEMBERS` stores current teacher and learner memberships. It has no effective-from/effective-to history.
- `SCHOOL_CLASSROOM_COURSES` maps a classroom to a course, but course enrollment and lesson progress are owned by Learning and are currently aggregated by course/enrollment, not by classroom.
- Attendance registers carry both `CLASSROOM_ID` and `COURSE_ID`, so manual attendance can be reported by classroom for the date of the register.
- Online sessions carry both `CLASSROOM_ID` and `COURSE_ID`; learner participation is recorded against the session and can be attributed to its classroom.
- The current assessment performance API is course-level. An attempt is associated with a course through assessment ownership, not with a classroom offering or a historically versioned classroom roster.

Consequently, joining course-level enrollment or assessment totals to every classroom assigned that course would duplicate the same learners and outcomes across classrooms. Current membership cannot safely reconstruct who belonged to a class at the time of an old session.

### Teacher attribution is partial

- `SCHOOL_CLASS_SCHEDULES` records `TEACHER_SUBJECT`, classroom, course, weekday and planned time. It is suitable for describing scheduled teaching coverage, subject to schedule changes and the absence of a schedule-history model.
- `SCHOOL_ONLINE_SESSIONS.CREATED_BY` records who created/scheduled an online session, but is not a canonical teacher assignment and should not be treated as proof that the creator delivered the class.
- Online participant rows record the teacher participant role, which can describe actual connection presence for online sessions.
- Manual attendance `CREATED_BY` and `MARKED_BY` identify register operations, not instructional quality.
- The available schema does not establish a complete, auditable teacher attribution chain for course publishing, lesson quality, homework review turnaround, or assessment grading turnaround.

A single teacher score or rank would therefore mix incomplete workload data with learner outcomes affected by many other factors.

## Decision

1. Do not add a classroom-level completion, progress, or assessment rate by copying course-level metrics onto each classroom.
2. Do not rank teachers or publish a composite teacher-performance score from the current data.
3. A future classroom report may safely begin with descriptive, source-native operational measures:
   - classroom and academic-year identity;
   - scheduled sessions in the selected interval, grouped by the teacher explicitly assigned on each schedule row;
   - ended online sessions by classroom;
   - learner participant count and half-duration participation among participants who joined;
   - manual attendance register and marked-record counts by classroom.
4. Keep manual attendance and online participation separate. Do not infer absent learners from non-joining participants or from an unversioned current roster.
5. Teacher reporting may show scheduled coverage and online delivery/presence as separate factual measures only. Label them as operational activity, not quality, effectiveness, or ranking.
6. Continue using half-open time intervals `[from,to)`, enforce the existing maximum 366-day range, require ADMIN, and return aggregates only (no learner subjects or personal records).

## Data prerequisites for trustworthy comparative outcomes

Before classroom completion or classroom assessment rates are implemented, introduce a durable offering/enrollment relationship that identifies the classroom offering for each learner enrollment, and preserve the relevant roster and assignment history. Assessment attempts must be traceable to that offering without relying on a current classroom membership join.

Before teacher outcome or service-quality measures are considered, add auditable ownership and lifecycle timestamps for the relevant teacher actions (for example, assignment of a teacher to an offering, lesson publication, homework review, and assessment grading). Define workload-adjusted denominators and minimum sample sizes. Publish definitions and exclusions alongside every metric.

## Consequences

- The next safe implementation can deliver classroom operational coverage and attendance/online participation, without presenting misleading course-level outcomes as class-level outcomes.
- Classroom completion and assessment comparison remain deferred until the data model can attribute learners and attempts to a classroom offering over time.
- Teacher quality ranking remains out of scope. Descriptive workload and delivery indicators must not be interpreted as causal measures of teacher effectiveness.

WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK
SET DEFINE OFF
DECLARE
  v_class_id CONSTANT VARCHAR2(36) := 'e1000002-0000-4000-8000-000000000001';
  v_course_id CONSTANT VARCHAR2(36) := 'e0000001-0000-4000-8000-000000000001';
  v_offering_id VARCHAR2(36) := 'e1000003-0000-4000-8000-000000000001';
  v_assessment_id CONSTANT VARCHAR2(36) := 'e0000002-0000-4000-8000-000000000001';
  v_session_id VARCHAR2(36);
  v_online_id VARCHAR2(36);
  v_learner VARCHAR2(255);
  v_member_id VARCHAR2(36);
  v_enrollment_id VARCHAR2(36);
  v_attempt_id VARCHAR2(36);
  v_answer_id VARCHAR2(36);
  v_question_id VARCHAR2(36);
  v_option_id VARCHAR2(36);
  v_correct_count NUMBER;
BEGIN
  INSERT INTO SCHOOL_CLASSROOM_OFFERINGS (ID, CLASSROOM_ID, COURSE_ID, STATUS, STARTED_AT, CREATED_BY, CREATED_AT)
  SELECT v_offering_id, v_class_id, v_course_id, 'ACTIVE', SYSTIMESTAMP, 'sample-data', SYSTIMESTAMP
  FROM DUAL WHERE EXISTS (SELECT 1 FROM SCHOOL_CLASSROOMS c WHERE c.ID = v_class_id)
    AND EXISTS (SELECT 1 FROM CATALOG_COURSES c WHERE c.ID = v_course_id)
    AND NOT EXISTS (
      SELECT 1 FROM SCHOOL_CLASSROOM_OFFERINGS o
      WHERE o.CLASSROOM_ID = v_class_id AND o.COURSE_ID = v_course_id AND o.STATUS = 'ACTIVE'
    );

  BEGIN
    SELECT o.ID INTO v_offering_id
      FROM SCHOOL_CLASSROOM_OFFERINGS o
     WHERE o.CLASSROOM_ID = v_class_id AND o.COURSE_ID = v_course_id AND o.STATUS = 'ACTIVE' AND ROWNUM = 1;
  EXCEPTION
    WHEN NO_DATA_FOUND THEN
      v_offering_id := NULL;
  END;

  FOR learner_no IN 1..12 LOOP
    v_learner := 'demo-learner-' || learner_no;
    v_member_id := 'e2000001-0000-4000-8000-' || LPAD(learner_no, 12, '0');
    v_enrollment_id := 'e2000002-0000-4000-8000-' || LPAD(learner_no, 12, '0');

    INSERT INTO SCHOOL_CLASSROOM_MEMBERS (ID, CLASSROOM_ID, USER_SUBJECT, MEMBER_ROLE, CREATED_AT)
    SELECT v_member_id, v_class_id, v_learner, 'LEARNER', SYSTIMESTAMP
    FROM DUAL WHERE EXISTS (SELECT 1 FROM SCHOOL_CLASSROOMS c WHERE c.ID = v_class_id)
      AND NOT EXISTS (
        SELECT 1 FROM SCHOOL_CLASSROOM_MEMBERS m
        WHERE m.CLASSROOM_ID = v_class_id AND m.USER_SUBJECT = v_learner AND m.MEMBER_ROLE = 'LEARNER'
      );

    INSERT INTO SCHOOL_CLASSROOM_MEMBER_HISTORY (ID, MEMBER_ID, CLASSROOM_ID, USER_SUBJECT, MEMBER_ROLE, STARTED_AT, ENDED_AT)
    SELECT 'e2000009-0000-4000-8000-' || LPAD(learner_no, 12, '0'), m.ID, m.CLASSROOM_ID, m.USER_SUBJECT, m.MEMBER_ROLE, m.CREATED_AT, NULL
    FROM SCHOOL_CLASSROOM_MEMBERS m
    WHERE m.CLASSROOM_ID = v_class_id AND m.USER_SUBJECT = v_learner AND m.MEMBER_ROLE = 'LEARNER'
      AND NOT EXISTS (
        SELECT 1 FROM SCHOOL_CLASSROOM_MEMBER_HISTORY h
        WHERE h.MEMBER_ID = m.ID AND h.ENDED_AT IS NULL
      );

    INSERT INTO LEARNING_ENROLLMENTS (ID, LEARNER_SUBJECT, COURSE_ID, OFFERING_ID, STATUS, ENROLLED_AT, UPDATED_AT)
    SELECT v_enrollment_id, v_learner, v_course_id, v_offering_id, 'ACTIVE', SYSTIMESTAMP - 20, SYSTIMESTAMP
    FROM DUAL WHERE EXISTS (SELECT 1 FROM CATALOG_COURSES c WHERE c.ID = v_course_id)
      AND EXISTS (SELECT 1 FROM SCHOOL_CLASSROOM_OFFERINGS o WHERE o.ID = v_offering_id)
      AND NOT EXISTS (SELECT 1 FROM LEARNING_ENROLLMENTS e WHERE e.ID = v_enrollment_id)
      AND NOT EXISTS (
        SELECT 1 FROM LEARNING_ENROLLMENTS e
        WHERE e.LEARNER_SUBJECT = v_learner AND e.COURSE_ID = v_course_id AND e.OFFERING_ID = v_offering_id
      );

    UPDATE LEARNING_ENROLLMENTS e
       SET e.OFFERING_ID = v_offering_id, e.UPDATED_AT = SYSTIMESTAMP
     WHERE e.ID = v_enrollment_id AND e.OFFERING_ID IS NULL
       AND EXISTS (SELECT 1 FROM SCHOOL_CLASSROOM_OFFERINGS o WHERE o.ID = v_offering_id);
  END LOOP;

  FOR learner_no IN 1..12 LOOP
    v_learner := 'demo-learner-' || learner_no;
    v_attempt_id := 'e2000007-0000-4000-8000-' || LPAD(learner_no, 12, '0');
    v_correct_count := MOD(learner_no, 3) + 1;

    INSERT INTO ASSESSMENT_ATTEMPTS (
      ID, ASSESSMENT_ID, LEARNER_SUBJECT, OFFERING_ID, STATUS, STARTED_AT, SUBMITTED_AT,
      EARNED_POINTS, TOTAL_POINTS, SCORE_PERCENT, PASSED, VERSION
    )
    SELECT v_attempt_id, v_assessment_id, v_learner, v_offering_id, 'SUBMITTED', SYSTIMESTAMP - 10,
      SYSTIMESTAMP - 10 + NUMTODSINTERVAL(10, 'MINUTE'),
      v_correct_count * 10, 30, ROUND(v_correct_count * 100 / 3), CASE WHEN v_correct_count >= 2 THEN 1 ELSE 0 END, 0
    FROM DUAL WHERE EXISTS (SELECT 1 FROM ASSESSMENTS a WHERE a.ID = v_assessment_id)
      AND EXISTS (SELECT 1 FROM SCHOOL_CLASSROOM_OFFERINGS o WHERE o.ID = v_offering_id)
      AND NOT EXISTS (SELECT 1 FROM ASSESSMENT_ATTEMPTS a WHERE a.ID = v_attempt_id);

    UPDATE ASSESSMENT_ATTEMPTS a
       SET a.OFFERING_ID = v_offering_id
     WHERE a.ID = v_attempt_id AND a.OFFERING_ID IS NULL
       AND EXISTS (SELECT 1 FROM SCHOOL_CLASSROOM_OFFERINGS o WHERE o.ID = v_offering_id);

    FOR question_no IN 1..3 LOOP
      v_answer_id := 'e2000008-0000-4000-8000-' || LPAD(learner_no * 10 + question_no, 12, '0');
      v_question_id := 'e0000004-0000-4000-8000-' || LPAD(question_no, 12, '0');
      v_option_id := 'e0000005-0000-4000-8000-' || LPAD(question_no * 10 + CASE WHEN question_no <= v_correct_count THEN 1 ELSE 2 END, 12, '0');

      INSERT INTO ASSESSMENT_ANSWERS (ID, ATTEMPT_ID, QUESTION_ID, UPDATED_AT)
      SELECT v_answer_id, v_attempt_id, v_question_id, SYSTIMESTAMP - 10
      FROM DUAL WHERE EXISTS (SELECT 1 FROM ASSESSMENT_ATTEMPTS a WHERE a.ID = v_attempt_id)
        AND EXISTS (SELECT 1 FROM ASSESSMENT_QUESTIONS q WHERE q.ID = v_question_id)
        AND NOT EXISTS (SELECT 1 FROM ASSESSMENT_ANSWERS ans WHERE ans.ID = v_answer_id)
        AND NOT EXISTS (
          SELECT 1 FROM ASSESSMENT_ANSWERS ans
          WHERE ans.ATTEMPT_ID = v_attempt_id AND ans.QUESTION_ID = v_question_id
        );

      INSERT INTO ASSESSMENT_ANSWER_OPTIONS (ANSWER_ID, OPTION_ID)
      SELECT v_answer_id, v_option_id
      FROM DUAL WHERE EXISTS (SELECT 1 FROM ASSESSMENT_ANSWERS ans WHERE ans.ID = v_answer_id)
        AND EXISTS (SELECT 1 FROM ASSESSMENT_OPTIONS opt WHERE opt.ID = v_option_id)
        AND NOT EXISTS (
          SELECT 1 FROM ASSESSMENT_ANSWER_OPTIONS ao
          WHERE ao.ANSWER_ID = v_answer_id AND ao.OPTION_ID = v_option_id
        );
    END LOOP;
  END LOOP;

  FOR session_no IN 1..4 LOOP
    v_session_id := 'e2000003-0000-4000-8000-' || LPAD(session_no, 12, '0');
    v_online_id := 'e2000005-0000-4000-8000-' || LPAD(session_no, 12, '0');

    INSERT INTO SCHOOL_ATTENDANCE_SESSIONS (ID, CLASSROOM_ID, COURSE_ID, ATTENDANCE_DATE, CREATED_BY, CREATED_AT)
    SELECT v_session_id, v_class_id, v_course_id, TRUNC(SYSDATE) - session_no * 7, 'sample-data', SYSTIMESTAMP
    FROM DUAL WHERE EXISTS (SELECT 1 FROM SCHOOL_CLASSROOMS c WHERE c.ID = v_class_id)
      AND EXISTS (SELECT 1 FROM CATALOG_COURSES c WHERE c.ID = v_course_id)
      AND NOT EXISTS (
        SELECT 1 FROM SCHOOL_ATTENDANCE_SESSIONS s
        WHERE s.ID = v_session_id
           OR (s.CLASSROOM_ID = v_class_id AND s.COURSE_ID = v_course_id AND s.ATTENDANCE_DATE = TRUNC(SYSDATE) - session_no * 7)
      );

    INSERT INTO SCHOOL_ONLINE_SESSIONS (ID, CLASSROOM_ID, COURSE_ID, TITLE, ROOM_NAME, STATUS, STARTS_AT, ENDS_AT, CREATED_BY, CREATED_AT, UPDATED_AT)
    SELECT v_online_id, v_class_id, v_course_id, 'Sample online lesson ' || session_no, 'sample-online-' || session_no, 'ENDED',
      SYSTIMESTAMP - NUMTODSINTERVAL(session_no * 5, 'DAY'), SYSTIMESTAMP - NUMTODSINTERVAL(session_no * 5, 'DAY') + NUMTODSINTERVAL(45, 'MINUTE'),
      'sample-data', SYSTIMESTAMP, SYSTIMESTAMP
    FROM DUAL WHERE EXISTS (SELECT 1 FROM SCHOOL_CLASSROOMS c WHERE c.ID = v_class_id)
      AND EXISTS (SELECT 1 FROM CATALOG_COURSES c WHERE c.ID = v_course_id)
      AND NOT EXISTS (
        SELECT 1 FROM SCHOOL_ONLINE_SESSIONS s
        WHERE s.ID = v_online_id OR s.ROOM_NAME = 'sample-online-' || session_no
      );

    FOR learner_no IN 1..12 LOOP
      v_learner := 'demo-learner-' || learner_no;
      INSERT INTO SCHOOL_ATTENDANCE_RECORDS (ID, SESSION_ID, LEARNER_SUBJECT, STATUS, MARKED_BY, MARKED_AT)
      SELECT 'e2000004-0000-4000-8000-' || LPAD(session_no * 100 + learner_no, 12, '0'), v_session_id, v_learner,
        CASE WHEN MOD(session_no + learner_no, 6) = 0 THEN 'ABSENT' WHEN MOD(learner_no, 7) = 0 THEN 'LATE' ELSE 'PRESENT' END,
        'sample-data', SYSTIMESTAMP
      FROM DUAL WHERE EXISTS (SELECT 1 FROM SCHOOL_ATTENDANCE_SESSIONS s WHERE s.ID = v_session_id)
        AND NOT EXISTS (
          SELECT 1 FROM SCHOOL_ATTENDANCE_RECORDS r
          WHERE r.SESSION_ID = v_session_id AND r.LEARNER_SUBJECT = v_learner
        );

      INSERT INTO SCHOOL_ONLINE_PARTICIPANTS (ID, SESSION_ID, USER_SUBJECT, MEMBER_ROLE, JOINED_AT, LEFT_AT, DURATION_SECONDS, LAST_SEEN_AT)
      SELECT 'e2000006-0000-4000-8000-' || LPAD(session_no * 100 + learner_no, 12, '0'), v_online_id, v_learner, 'LEARNER',
        SYSTIMESTAMP - NUMTODSINTERVAL(session_no * 5, 'DAY'),
        SYSTIMESTAMP - NUMTODSINTERVAL(session_no * 5, 'DAY') + NUMTODSINTERVAL(30, 'MINUTE'),
        900 + MOD(learner_no, 5) * 360,
        SYSTIMESTAMP - NUMTODSINTERVAL(session_no * 5, 'DAY') + NUMTODSINTERVAL(30, 'MINUTE')
      FROM DUAL WHERE EXISTS (SELECT 1 FROM SCHOOL_ONLINE_SESSIONS s WHERE s.ID = v_online_id)
        AND NOT EXISTS (
          SELECT 1 FROM SCHOOL_ONLINE_PARTICIPANTS p
          WHERE p.SESSION_ID = v_online_id AND p.USER_SUBJECT = v_learner
        );
    END LOOP;
  END LOOP;
END;
/
COMMIT;
EXIT SUCCESS

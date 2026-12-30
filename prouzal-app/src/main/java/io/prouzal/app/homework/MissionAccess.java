package io.prouzal.app.homework;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

final class MissionAccess {
    private MissionAccess() {}
    static void requireLearner(JdbcTemplate jdbc, String homework, String learner) {
        Integer denied = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASS_MISSIONS m WHERE m.HOMEWORK_ID=? AND (NOT EXISTS (SELECT 1 FROM SCHOOL_CLASSROOM_MEMBERS lm WHERE lm.CLASSROOM_ID=m.CLASSROOM_ID AND lm.USER_SUBJECT=? AND lm.MEMBER_ROLE='LEARNER') OR (m.TARGET_SUBJECT IS NOT NULL AND m.TARGET_SUBJECT<>?))", Integer.class, homework, learner, learner);
        if (denied != null && denied > 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    static void requireOpen(JdbcTemplate jdbc, String homework) {
        jdbc.query("SELECT h.ID FROM SCHOOL_HOMEWORK h JOIN SCHOOL_CLASS_MISSIONS m ON m.HOMEWORK_ID=h.ID WHERE h.ID=? FOR UPDATE OF h.ID", (row, index) -> row.getString(1), homework);
        Integer closed = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASS_MISSIONS m JOIN SCHOOL_HOMEWORK h ON h.ID=m.HOMEWORK_ID WHERE m.HOMEWORK_ID=? AND m.CLOSE_AT_DUE=1 AND h.DUE_AT IS NOT NULL AND h.DUE_AT<=SYSTIMESTAMP", Integer.class, homework);
        if (closed != null && closed > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Mission deadline has passed");
    }
}

package com.ctfprank;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Immutable representation of a 10-question row in ctf_friend_quiz.quiz_submissions.
 */
public record Submission(
        long id,
        String participantName,
        String favouritePerson,
        String secretTalent,
        String irritatingPerson,
        String biggestDream,
        String invisibleDay,
        String dumbestLie,
        String firstMessageBored,
        String biggestExcuse,
        String neverTellParents,
        String knowsAllSecrets,
        String submittedAt
) {

    private static final DateTimeFormatter ISO_UTC = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    public static Submission fromResultSet(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("submitted_at");
        String formattedTime = ts != null
                ? ts.toInstant().atOffset(ZoneOffset.UTC).format(ISO_UTC)
                : "";
        return new Submission(
                rs.getLong("id"),
                rs.getString("participant_name"),
                rs.getString("favourite_person"),
                rs.getString("secret_talent"),
                rs.getString("irritating_person"),
                rs.getString("biggest_dream"),
                rs.getString("invisible_day"),
                rs.getString("dumbest_lie"),
                rs.getString("first_message_bored"),
                rs.getString("biggest_excuse"),
                rs.getString("never_tell_parents"),
                rs.getString("knows_all_secrets"),
                formattedTime
        );
    }

    public String toJson() {
        return "{"
                + "\"id\":" + id + ","
                + "\"participantName\":" + JsonUtil.quote(participantName) + ","
                + "\"favouritePerson\":" + JsonUtil.quote(favouritePerson) + ","
                + "\"secretTalent\":" + JsonUtil.quote(secretTalent) + ","
                + "\"irritatingPerson\":" + JsonUtil.quote(irritatingPerson) + ","
                + "\"biggestDream\":" + JsonUtil.quote(biggestDream) + ","
                + "\"invisibleDay\":" + JsonUtil.quote(invisibleDay) + ","
                + "\"dumbestLie\":" + JsonUtil.quote(dumbestLie) + ","
                + "\"firstMessageBored\":" + JsonUtil.quote(firstMessageBored) + ","
                + "\"biggestExcuse\":" + JsonUtil.quote(biggestExcuse) + ","
                + "\"neverTellParents\":" + JsonUtil.quote(neverTellParents) + ","
                + "\"knowsAllSecrets\":" + JsonUtil.quote(knowsAllSecrets) + ","
                + "\"submittedAt\":" + JsonUtil.quote(submittedAt)
                + "}";
    }
}

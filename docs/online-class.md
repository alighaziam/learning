# Online classroom

## Scope and provider
The first online-class slice uses LiveKit as the SFU/media transport. The application owns class membership, session lifecycle, attendance participation records, and short-lived access-token issuance. LiveKit carries real-time audio/video and participant data; media is not proxied through the Spring Boot application.

The backend is provider-configurable through:
- `PROUZAL_LIVEKIT_URL` (WebSocket URL, e.g. `wss://your-livekit-host`)
- `PROUZAL_LIVEKIT_API_KEY`
- `PROUZAL_LIVEKIT_API_SECRET`

These map to `prouzal.livekit.url`, `prouzal.livekit.api-key`, and `prouzal.livekit.api-secret`. Keep the API secret only in backend deployment secrets. The frontend receives a signed room token, never the API secret. A LiveKit server (self-hosted or managed) must be deployed separately; without credentials the join endpoint returns 503 and does not issue a token.

## Session lifecycle
- A teacher can schedule a session only for a classroom they belong to and a course assigned to that classroom.
- A teacher starts and ends only sessions belonging to their classroom.
- Only a teacher or learner who is a member of the session's classroom can request a join token.
- Tokens are signed HS256 JWTs with a 10-minute lifetime, restricted to one room and one identity. Authorized teachers and learners can publish and subscribe in their own classroom room.
- Joining, leaving, reconnect duration, and teacher participant reports are recorded in `SCHOOL_ONLINE_PARTICIPANTS`. The browser sends a presence heartbeat every 20 seconds; when a tab closes unexpectedly, unconfirmed time is capped to a 30-second grace window rather than counting the entire offline gap.
- A dedicated attendance register is created for the online session when no manual register already exists for that classroom/course/date. Learners start as ABSENT and are marked PRESENT when accumulated connected time reaches at least 50% of the scheduled session duration. A pre-existing manual register is never overwritten.
- Session and participant history is retained; leaving updates the participant's active presence row instead of deleting it.

## APIs
- `POST /api/v1/teacher/classes/{classId}/online-sessions`
- `GET /api/v1/teacher/online-class-options?page=&size=&q=`
- `GET /api/v1/teacher/online-sessions?page=&size=&q=`
- `GET /api/v1/me/online-sessions?page=&size=&q=`
- `POST /api/v1/teacher/online-sessions/{sessionId}/start`
- `POST /api/v1/teacher/online-sessions/{sessionId}/end`
- `POST /api/v1/online-sessions/{sessionId}/join`
- `POST /api/v1/online-sessions/{sessionId}/heartbeat` (every 20 seconds while connected)\n- `POST /api/v1/online-sessions/{sessionId}/leave`
- `GET /api/v1/teacher/online-sessions/{sessionId}/participants`
- `GET /api/v1/teacher/online-sessions/{sessionId}/learners`
- `GET /api/v1/teacher/online-sessions/{sessionId}/breakouts`
- `POST /api/v1/teacher/online-sessions/{sessionId}/breakouts`
- `PUT /api/v1/teacher/online-sessions/{sessionId}/breakouts/{breakoutId}/members`
- `POST /api/v1/online-sessions/{sessionId}/join?breakoutId={breakoutId}` (optional for teachers; learner room is resolved from the server-side assignment)

## Current boundaries and follow-up
This slice provides scheduling, role-scoped room access, browser audio/video, microphone/camera controls, real-time room chat, a shared freehand whiteboard, participant presence, and automatic attendance based on accumulated connection duration. The shared whiteboard supports freehand strokes, undo, synchronized snapshots for reconnecting participants, and PNG export. Session lists provide database-backed title search and pagination; teachers choose from their assigned classes and published course assignments by display name. LiveKit reconnect events and connection quality are surfaced in the room UI.

Recording and playback are intentionally gated until school-approved retention, deletion, parental/learner consent, and access policies are defined. Parent observer access is also gated until the parent-to-learner relationship model is approved. Teachers can create breakout rooms, assign classroom learners to one room per session, inspect assignments, and join a selected room; learner join tokens are routed to their server-assigned breakout room. Teachers can delete individual chat messages or clear the in-room chat using teacher-identity-verified LiveKit control messages. Chat history remains transient and is not persisted; message moderation is limited to delete/clear (no mute, report queue, or retention/audit history).

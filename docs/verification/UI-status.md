UI verification handoff
=======================
Last visually verified screen in this correction session: none.
Current stage: shared theme and controls. Do not treat subsequent screens as complete.

Graphical blocker: sandbox rejects AF_UNIX connect to /tmp/.X11-unix/X0,
X1 and X99 with EPERM. XAUTHORITY is readable. The available extracted
/tmp/ridecircle-xvfb/usr/bin/Xvfb cannot bind listening sockets either.
No X11 permission changes were made.

Implemented, awaiting visual verification:
- Neutral/violet theme and popup/calendar/input styling.
- Removed whole-content fade triggered by every background callback.
- Success messages use toasts; unexpected errors use safe text with diagnostic logging.
- Main discovery filter updates retain controls.
- Shared countdown, invitation deadline capped at departure.
- Submission-time frontend date/time checks; backend retains future-time enforcement
  and now requires return departure strictly after outbound arrival.

Run from a terminal in the normal graphical desktop:
    cd /home/sayed/Projects/RideCircle_Fresh_Start
    bash scripts/run-app.sh

In a second terminal in that same desktop session, capture after each workflow:
    java /tmp/RideCircleCapture.java /tmp/ridecircle-shared-controls.png

Both terminals must inherit the desktop DISPLAY and XAUTHORITY.
Do not use xhost + or change socket permissions.
Next: inspect shared controls and Instant, then redesign publishing.

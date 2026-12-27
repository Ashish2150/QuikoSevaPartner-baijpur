# QuikoSeva Partner prototype

This is a standalone Android application for previewing a partner-facing free-home-visit workflow.
It currently runs in **demo-only mode**:

- The demo entry is not authentication and does not create a session.
- Booking and profile data are synthetic local fixtures, not customer-app or server data.
- The inbox filters fixtures by demo partner ID; this is UI behavior only, not a security boundary.
- The inbox contains examples for the 10 statuses used for free home visits; `Refunded` is intentionally omitted because these visits are free. Demo status buttons follow the applicable customer-app transition graph; changes are in-memory fixtures only and are not sent to a server.
- No customer contact, payment, or notification action is connected.
- The UI shows free home visits only and never collects payment.
- Appearance (System, Light, Dark) is stored locally in DataStore. Exiting the demo clears its in-memory identity.

The customer project currently exposes a mocked Google sign-in without partner-role claims, customer-owned booking models, and no partner assignment or mutation API. Demo statuses mirror the applicable customer-app `BookingStatus` values and `BookingRules` transitions; the refund status and refund transitions are excluded for free home visits. This duplicate model exists for this isolated prototype and must be replaced by shared/server-authoritative rules for production. Its documented notification helper has no FCM delivery integration. Production partner workflows must wait for a backend contract that defines partner authentication/authorization, assigned-booking reads and privacy-filtered details, supported actions and transitions, profile/session behavior, and push delivery. Replace the fixture repository with that authorized contract before enabling real partner access; do not treat local filtering as authorization.

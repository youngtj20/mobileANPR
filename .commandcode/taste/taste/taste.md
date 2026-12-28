# Taste
- Wants theming to cover light, dark, and auto (system-following) modes with a visible toggle that persists the choice — don't hardcode a single mode. Confidence: 0.65
- Data-bearing results (e.g. the mobile search result sheet) should be rendered on a light surface regardless of an otherwise dark app shell — explicitly "should not be in dark mode". Confidence: 0.7
- Prefers wide, generously spaced layouts over narrow default dialogs (wants sheets widened to near-full width) with richer visual polish — icons, cards, status colors. Confidence: 0.6
- When text sits on a fixed-size graphic badge (e.g. a licence-plate background), wants the font auto-fitted to fill the badge face — compact container, but maximum legible text inside it. Confidence: 0.55
- Device-facing endpoints should not require a user login: identify the client by a stable device ID + friendly device name on every request, and let admins control access server-side (suspend/reactivate devices, push targeted messages) instead of issuing user credentials to the app. Confidence: 0.7
- In the mobile result sheet, document status should be the visual emphasis: push back until the status text is large, and keep the plate badge compact (sacrifice plate background/font size rather than status legibility). Confidence: 0.6
- UI changes are expected to keep web dashboard and Android app in parity — applying a visual treatment in one client should be mirrored in the other. Confidence: 0.6
- Keep all secrets and third-party API tokens in `.env.local` only — never hardcoded, and never shipped to the mobile client; the app must authenticate as a user against the server, which holds the external Bearer token server-side. Confidence: 0.85

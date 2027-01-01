# Engineering decisions

- Preserve Java and Views, package app.rwun, offline operation, consent and stable upgrade identity. Retain stored formats and historical data. Require separate approval for destructive migrations and new infrastructure.
- Keep regression fixes small and independently reviewed. Require synthetic emulator checks for Android feature integration and main merges. Physical S23 testing requires separate permission and is independent of merge eligibility.
- Separate CI from distribution. Only an explicitly authorised matching version tag on main may initiate publication.
- Keep operational notes, raw fixtures and reports local. Keep sanitised engineering decisions and the roadmap in Git.

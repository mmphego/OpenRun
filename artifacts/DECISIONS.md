# Engineering decisions

- Preserve Java and Views, package app.rwun, offline operation, consent and stable upgrade identity. Retain stored formats and historical data. Require separate approval for destructive migrations and new infrastructure.
- Keep regression fixes small and independently reviewed. S23 acceptance gates app releases to main. Synthetic emulator checks gate Android feature integration.
- Separate CI from distribution. Only an explicitly authorised matching version tag on main may initiate publication.
- Keep operational notes, raw fixtures and reports local. Keep sanitised engineering decisions and the roadmap in Git.

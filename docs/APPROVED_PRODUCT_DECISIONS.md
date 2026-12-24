# EXTENZA — Approved Product Decisions

**Decision date:** 2026-12-24  
**Status:** Approved by the product owner  
**Repository:** PeareMichael/Extenza  
**Branch:** feature/github-link-plugin-install

These decisions establish the approved product direction and supplement the authoritative Master Development Plan. They supersede conflicting draft assumptions. They do not authorise spending, public release, or other approval-gated actions.

## Approved decisions

1. **Browser identity:** EXTENZA is a complete browser platform with a plugin ecosystem.
2. **Initial platform:** Android first; prepare the architecture for other platforms later.
3. **Experience:** Modern, polished, and simple.
4. **Visual identity:** Preserve the approved futuristic DNA double-helix logo, electric blue, cyan, purple, and premium dark aesthetic.
5. **Independence:** Core browsing and locally supported plugins must work locally; cloud services are optional.
6. **Rendering engine:** Evaluate Android WebView against maintainable alternatives and select based on security, compatibility, performance, licensing, support, and long-term maintenance evidence.
7. **Tabs and navigation:** Enhanced tabs, tab management, and custom navigation are plugin-provided. The core retains only the minimum essential navigation and recovery controls required for safe, independent browsing.
8. **Plugin ecosystem:** Support user-created and third-party plugins, subject to security controls.
9. **Plugin programming:** JavaScript and TypeScript initially; design adapters so additional runtimes can be evaluated later.
10. **Distribution:** Manual plugin installation initially; a catalogue/marketplace may follow.
11. **Plugin communication:** Allow plugin-to-plugin communication only through controlled, permission-checked APIs.
12. **AI:** AI functionality is supplied by optional plugins, not a mandatory core dependency.
13. **Automation:** Support advanced automation with explicit permissions, safeguards, visibility, and user controls.
14. **Privacy:** Privacy-first design and minimal data collection.
15. **Accounts and synchronisation:** No account required for core browsing; optional accounts and cloud synchronisation may be added later.
16. **Monetisation:** Defer the business model decision.
17. **Open source:** Defer the source-licensing/publication decision.
18. **Developer tools:** Long-term direction includes a visual Plugin Studio, SDK, and optional AI-assisted creation.
19. **Compatibility:** Android first, with architecture prepared for desktop and other platforms; do not build all platforms initially.
20. **Development autonomy:** The assistant may make routine product, technical, architecture, sequencing, implementation, testing, documentation, and repair decisions independently within the approved scope. Interrupt only for essential user input, spending/paid commitments, credentials or security-sensitive access, legal commitments, public release/deployment, destructive or materially irreversible actions, major scope changes, or significant unresolved security risks.
21. **Replaceable plugin installation:** Keep the installation system separate from the provider-agnostic plugin framework, connected through a stable, versioned handoff contract. Plan support for local ZIP import, GitHub releases, a future catalogue/marketplace, and additional compatible distribution sources (such as other hosting or storage providers). All sources must pass through the same framework-owned package validation, signature, publisher-trust, and permission-review gates. This is an architectural direction; it does not require implementing every source in the initial release.
22. **GitHub installer foundation:** The first installer experience is built into EXTENZA's browser-app Plugin Manager and uses a simple **Paste GitHub link → Go → Install** workflow. GitHub is the first replaceable source adapter, not the limit of the architecture. Go retrieves and checks a suitable public release ZIP; Install sends it through the shared framework admission/security path. Publisher trust and requested permissions remain subject to explicit user review, and successfully installed plugins remain disabled until the user enables them. Do not build a marketplace or additional providers as part of this first version.
23. **Full personal-use APK only:** Deliver only the complete, signed personal-use EXTENZA app. Never provide, upload, or hand over debug APKs or debug-build downloads. CI may run source compilation, tests, and lint checks but must not create or publish APK artifacts. The final APK must be signed using the user's retained, user-controlled signing identity so future updates remain installable over the existing app. Never generate a disposable signing identity for a deliverable or publish the personal APK in the public repository's Actions artifacts. Until a secure user-controlled signing and private delivery path is available, CI output is verification evidence only and is not an APK release.

## Interpretation and constraints

- “Complete browser platform” describes the long-term product, not a requirement to implement every advanced capability in the first release.
- Preserve the independently functioning browser foundation. If plugins are disabled, missing, incompatible, or crash, users must still be able to enter a URL/search, render pages, and perform essential navigation and recovery.
- Plugin-first tabs/navigation means advanced tab systems and custom navigation are extensions; it does not remove essential core controls.
- Local-first does not prohibit optional cloud services. Any feature that sends user data off-device must disclose its data flows and obtain appropriate consent.
- Third-party plugins must be treated as untrusted. No plugin may bypass the permission broker, sandbox, user consent, or security boundaries.
- Marketplace, accounts/sync, visual studio, AI-assisted creation, monetisation, and additional runtimes are roadmap decisions/capabilities, not automatic first-release commitments.
- No paid service, mandatory account, subscription, external commitment, or public release is authorised by these decisions.
- The browser engine remains an evidence-based engineering choice, not a preselected technology.

## Remaining essential product decisions

**None currently outstanding.** The deferred choices above are intentionally postponed and can be revisited when the relevant roadmap stage is reached. Routine engineering selections are delegated within the approved boundaries.

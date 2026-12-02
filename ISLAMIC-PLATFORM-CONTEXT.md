# Islamic Platform — Project Context

## Project purpose

This repository will also host a modular Islamic platform. The existing **StorefrontKit** project is legacy work and is intentionally preserved unchanged. This context document records the new platform direction; it does not replace, delete, or modify StorefrontKit.

The platform will begin with four independent modules:

1. **Qur'an and tafsir** — Qur'anic text with sourced, reviewable tafsir and navigation by surah and verse.
2. **Prayer times and Qibla** — prayer-time information and Qibla direction.
3. **Adhkar** — organized remembrance content, with its sources recorded.
4. **Daily content** — a curated daily presentation of sourced material.

Hadith, Seerah, and Fiqh may be introduced later as separate modules. They are not part of this initial implementation step.

## First module: Qur'an and tafsir

The first planned module is Qur'an and tafsir. **Tafsir al-Muyassar** is the primary tafsir choice. The content model and user experience should allow later addition and user selection of **Tafsir Ibn Kathir** and **Tafsir al-Sa'di** without coupling tafsir content to application code.

No Qur'anic text or tafsir content is added by this documentation change. Before implementation or publication, the exact source editions, provenance, usage/licensing terms, and verification process must be established.

## Content and review principles

- Do not introduce religious content without a traceable, appropriate source.
- Keep religious content separate from application code and in a format suitable for review.
- Record source and reference information for each content collection or item as appropriate.
- Require human review before religious content is published.
- Do not provide automated fatwas or present generated answers as religious rulings.
- Preserve the integrity of Qur'anic text; validate imported text and its ordering against the selected authoritative source.

## Architecture principles

- Keep the platform modular: each major subject area is an independently maintainable module.
- Keep content/data separate from presentation and application logic.
- Design the tafsir layer to support multiple named tafsir sources, with al-Muyassar as the initial default and Ibn Kathir and al-Sa'di as future options.
- Do not assume a framework, hosting provider, data source, or additional feature until it is agreed.

## Repository and change workflow

- The existing StorefrontKit files and behavior are out of scope for the Islamic platform documentation task and must remain untouched.
- Work on a dedicated branch; never commit directly to `main`.
- Make one clearly scoped change at a time and keep pull requests small.
- Modify only files explicitly approved for the current step.
- Pause for the user's review and approval before proceeding to implementation.
- This document records project context only. It does not authorize Qur'an code, religious content imports, or changes to existing StorefrontKit files.

## Initial scope status

This document is the initial project-context record only. The next implementation step requires a separate review and explicit approval.

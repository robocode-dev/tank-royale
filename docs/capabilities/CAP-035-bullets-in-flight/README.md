---
id: CAP-035
type: capability
goal: G-001
status: draft
links: [G-001, ADR-008, ADR-042, CAP-028]
title: Bullets in flight
---

# CAP-035 — Bullets in flight

A bullet flies in a straight line from the bot that fired it, until it hits a bot, another bullet or a wall. Bots calculate where a bullet is from the turn it was fired, so the turn in which it hits, and where the events say it was, must be the same every time. They follow Classic Robocode.

# Security policy

## Reporting a vulnerability

Please report it privately, not in a public issue: on GitHub, open
[Report a vulnerability](https://github.com/zcecc22/rune/security/advisories/new). Say which
version you use, what an attacker needs and what they get. A way to reproduce it helps most.

Rune is maintained by one person, so there is no guaranteed response time. You will be credited in
the advisory unless you'd rather not be. There is no bounty.

A flaw in the upstream app, [HeliBoard](https://github.com/HeliBorg/HeliBoard), belongs with that
project. Tell Rune too if it affects Rune.

## Which versions get fixes

Only the latest release. A fix is published as a new version, not backported.

## What counts

A keyboard sees everything you type. Rune promises that what you type goes to the app you are typing
in and nowhere else: it has no permissions, so no network access, and stores or logs nothing you type.
Anything that breaks that is a vulnerability.

Rune can't protect you from the app you type in, from another app with accessibility access, or
from a phone that is itself compromised.

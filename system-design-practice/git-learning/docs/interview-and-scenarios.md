# Interview Questions and Architecture Scenarios

Answer aloud first, then expand.

## Technical questions

<details><summary><b>1. What happens internally with <code>git commit</code>?</b></summary>

Git writes trees from the index, then a commit object with tree, parent, author and message. The current branch then points to it, and the reflog gets an entry. The blobs already exist since `git add`.
</details>

<details><summary><b>2. Merge or rebase?</b></summary>

Rebase for private branches before integration, merge for shared ones. The deciding question is whether someone else has based work on the commits. For the team, one uniform method matters more than which one.
</details>

<details><summary><b>3. Difference between reset, revert and restore?</b></summary>

`reset` moves the branch, `revert` adds an opposite commit, and `restore` changes files only. On shared branches, use `revert`.
</details>

<details><summary><b>4. Someone ran <code>reset --hard</code> and lost three commits. What now?</b></summary>

`git reflog`, then `git branch rescue <id>`. Changes never committed or staged can only come from the IDE's local history.
</details>

<details><summary><b>5. Why can a merge without conflicts break the build?</b></summary>

Git merges lines, not meaning. One side renames a method, the other adds a new call. Remedy: test the merge result, ideally with a merge queue.
</details>

<details><summary><b>6. A reverted feature is merged again, but the code is missing. Why?</b></summary>

The old commits are already ancestors of `main`, so Git does not consider them again. Revert the revert first.
</details>

<details><summary><b>7. Is <code>--force-with-lease</code> safe?</b></summary>

Not completely. A background fetch updates `origin/x`, and the lease then succeeds. `--force-if-includes` closes this gap.
</details>

<details><summary><b>8. What is the difference between shallow, partial and sparse?</b></summary>

Shallow cuts history, partial leaves out objects and loads them on demand, sparse limits the working tree. Developers benefit from partial and sparse, short CI jobs from shallow.
</details>

## Scenarios

### A. Merge hell

> 40 developers, one monolith, `develop` branch, monthly release. The last merge took a week.

<details><summary>Possible approach</summary>

- **Measure:** branch lifetime, conflict files, build time.
- **Cause:** late integration, not lack of skill. A different merge tool does not help.
- **Steps:** speed up the pipeline → limit branch lifetime → feature flags → merge queue → abolish `develop`.
- **Architecture:** split hotspots by domain (package by feature, Spring Modulith).
- **Risk:** trunk-based without tests moves the errors to production. Therefore the order matters.
</details>

### B. Hotfix with an untested `main`

> Production runs 2.3.0. `main` contains 60 further commits. A payment bug costs money every minute.

<details><summary>Possible approach</summary>

1. Flag off or redeploy 2.2.x, if the schema permits.
2. Branch `release/2.3` from tag `v2.3.0`, a minimal fix with a regression test, tag `v2.3.1`.
3. The same fix on `main`, on the same day, linked in the ticket.
4. Afterwards: why was `main` not releasable?
</details>

### C. Production key in a public repository

<details><summary>Possible approach</summary>

Revoke immediately, check logs since the commit, inform the security team and, if personal data is affected, data protection. Only then clean the history. Next: push protection, scan of all repositories, short-lived credentials. The mistake is a system problem, not a reason to blame someone.
</details>

### D. Monorepo for 15 microservices?

> Management wants "one repository like Google".

<details><summary>Possible approach</summary>

Ask for the problem to be solved. Usually it is divergent dependencies or coordinated changes. Count joint changes over six months. Options: monorepo per domain, a common BOM with Renovate, or a complete monorepo with build cache and CODEOWNERS. Large companies operate their own tools and teams for this, which belongs in the cost estimate.
</details>

### E. Subversion migration

> 12 years of history, 8 GB, many JARs in `lib/`.

<details><summary>Possible approach</summary>

- Migrate only required branches and tags, map authors.
- Replace JARs with Maven dependencies and remove them from the history.
- Alternative: import only the last state plus a read-only SVN archive. It is much cheaper and often sufficient, but clarify audit requirements.
- Rehearse several times, then a short freeze. No two-way synchronisation.
</details>

## Checklist for a repository review

- [ ] Clone and build work with one command, without tribal knowledge
- [ ] `.gitignore` and `.gitattributes` present, no binaries or secrets in history
- [ ] `main` protected, checks required, merge result tested
- [ ] Branches live days, not weeks
- [ ] Running artifact → commit in under a minute
- [ ] Rollback practised, including database
- [ ] Owner defined for every directory
- [ ] ADRs in the repository
- [ ] Workflows with minimal rights and pinned actions
- [ ] Backup restored on a trial basis

---

[Index](../README.md)

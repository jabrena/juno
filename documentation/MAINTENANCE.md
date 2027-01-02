# Maintenance

Some **User prompts** designed to help in the maintenance of this repository.

## Begin a new release

### Bump a new Snapshot version

```bash
# Maven command to update the maven version to next minor version
./mvnw versions:set -DnewVersion=0.4.0-SNAPSHOT
./mvnw versions:commit

## Finish a release

# Prompt to provide a release changelog
Can you update the current changelog for 0.3.0 comparing git commits in relation to 0.2.0 tag. Use  @https://keepachangelog.com/en/1.1.0/  rules

```

## Release process

- [x] Confirm the release scope and finalise the 0.3.0 release notes.
- [ ] Review git changes for hidden issues (Manual) https://github.com/jabrena/juno/compare/0.2.0...feature/release-030
- [ ] Manually update `CHANGELOG.md` with the 0.3.0 changes, fixes, breaking changes, and migration notes; do not rely on JReleaser to modify it.
- [ ] Run the complete Maven verification suite, including formatting, Enforcer, dependency analysis, unit tests, and generated-artifact/toolchain checks.
- [ ] Verify all publishable modules use version `0.3.0`; keep non-publishable modules excluded from Maven Central.
- [ ] Review Maven Central publication: sources and Javadoc JARs, detached GPG signatures, deployment name, exclusions, and validation settings.
- [ ] Verify the GitHub Actions release workflow runs only from `main` and accepts `0.3.0`.
- [ ] Verify the release secrets are still configured and valid: `CENTRAL_USERNAME`, `CENTRAL_TOKEN`, `MAVEN_GPG_PRIVATE_KEY`, `MAVEN_GPG_KEYNAME`, and `MAVEN_GPG_PASSPHRASE`.
- [ ] Validate JReleaser metadata, release tag/version handling, GitHub release creation, and generated release notes.
- [ ] Perform a JReleaser dry run or equivalent preflight and resolve configuration or credential issues.
- [ ] Dispatch the release workflow for `0.3.0`.
- [ ] Confirm Maven Central validates the deployment and publish it from the Central Portal.
- [ ] Confirm JReleaser creates the GitHub `0.3.0` release with the expected artifacts and checksums.
- [ ] Verify published Maven artifacts, POM metadata, sources, Javadocs, signatures, and checksums from a clean Maven resolution.
- [ ] Verify GitHub release assets and release notes, including documentation and source links.
- [ ] Update the repository to the next development version, such as `0.4.0-SNAPSHOT`, and commit the post-release change.
- [ ] Run the standard build and release smoke checks after the post-release version update.
- [ ] Update CONTRIBUTORS.md
- [ ] Optionally validate generated site HTML with Nu Html Checker (see [Validate site HTML](#validate-site-html-on-demand))
- [ ] Verify that Pipeline is in Green

---

- [ ] Update Skills Registry
- [ ] Tag repository
- [ ] Create article
- [ ] Communicate in social media

---


```bash
# Review Skill registries
https://github.com/jabrena/juno
https://tessl.io/registry/skills/submit
npx tessl skill review ./skills/xxx
cd target && npx skills add jabrena/plinth --all --agent cursor && cd ..
```

---

```bash
# Prompt to provide a release changelog
Can you update the current changelog for 0.3.0 comparing git commits in relation to 0.2.0 tag. Use  @https://keepachangelog.com/en/1.1.0/  rules

# Maven command to update the maven version to next minor version
./mvnw versions:set -DnewVersion=0.3.0
./mvnw versions:commit

## Tagging process
git tag --list
git tag 0.3.0
git push --tags
```

## Validate site HTML (on demand)

After regenerating the GitHub Pages site into `docs/` (`./mvnw clean generate-resources -pl site-generator -P site-update`), you can run the [Nu Html Checker (vnu)](https://validator.github.io/validator/) manually with JBang. This is **not** part of the default Maven build; use it when reviewing site/HTML quality.

Requires [JBang](https://www.jbang.dev/) on `PATH`. First run may prompt to trust the validator catalog.

```bash
# Validate only *.html / *.htm / *.xhtml under docs/ (skip feeds, images, and other non-HTML)
jbang vnu@validator/validator --skip-non-html --format text docs
```

Useful options:

```bash
# Errors only (quieter)
jbang vnu@validator/validator --skip-non-html --errors-only --format text docs

# Single page
jbang vnu@validator/validator --skip-non-html --format text docs/index.html
```

Without `--skip-non-html`, pointing vnu at the `docs/` directory also tries to parse Atom feeds, images, and other assets as HTML and produces large amounts of noise.
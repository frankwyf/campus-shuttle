# Release process

## Candidate checks

1. Run the CI checks on the candidate commit and review security findings.
2. Review the complete Git history, tracked files, generated artifacts, dependency licenses and synthetic data.
3. Rebuild from a clean checkout and verify the API, web, Android and iOS simulator paths.
4. Confirm the repository name, visibility, license, commit and release notes with the owner before publication.

## GitHub settings

Enable pull requests and required CI checks on the default branch. Enable Dependabot alerts and updates, private vulnerability reporting and code scanning where available. The security workflow runs CodeQL and dependency review on public repositories. Availability and limits depend on GitHub settings and plan.

## Release

Create a version tag on a reviewed commit from `main`. Run the manual release workflow with that existing tag. It verifies the tag is reachable from `main`, rebuilds the API and web, checks the mobile source, and creates a source archive and a CycloneDX inventory of packaged API libraries and locked client packages. It scans the release artifacts for common sensitive paths and credentials before publishing checksums. The workflow requires explicit invocation and repository write permission.

The published body includes the reviewed Chinese, Japanese and English notes
from `docs/releases/<tag>-<language>.md`, followed by GitHub's generated change
list. Repository links in the notes are pinned to the release commit. All three
note files must exist before running the workflow.

Debug APKs are intended for local testing and can contain build paths. Android and iOS distribution signing, HTTPS endpoint configuration and app store submission are separate processes. Never commit signing keys or provisioning profiles. After publication, verify anonymous clone, Quick Start, required checks, tag, release assets and checksums.

The inventory covers packaged Java libraries, npm packages and hosted Dart packages. Native Android and iOS transitive dependencies require separate platform inventories before distributing signed applications.

## Showcase

Configure GitHub Pages to use Actions. After approving the public content,
manually run Publish showcase on `main` with the released version, such as
`0.6.0`. The workflow requires a published, non-prerelease tag at the exact
dispatched commit. It deploys a static synthetic planner and product screenshots.
Preview the candidate locally with
`python3 scripts/build-site.py --output /private/path/to/preview --release-version 0.6.0`
and serve the directory with a local HTTP server. Candidate previews can link to
the future tag, which becomes available after release.

The showcase includes a browser-only cancellation, replacement and seat confirmation scenario, timetable references
for fixed assistant examples, and screenshots of passenger, operations, import,
reservation and assistant workflows. Language selection covers English, Chinese
and Japanese. The showcase makes no API or model requests. Product guides and
the release link use the `published` value in `project-versions.json` for the checked-in site. The
`development` value controls application builds and candidate artifacts. Update
the published value after the corresponding release exists and Pages has been
approved. The deployment can render the approved release directly from its tag
commit. To synchronize the checked-in site afterward, update the published value,
run `python3 scripts/sync-versions.py` and review the generated changes.

## Private candidate review

Fetch main and use its full SHA with
`bash scripts/build-candidate.sh FULL_SHA /private/path/to/new-candidate`.
The script builds from a clean archive and checks the API, Web, Android
inventory, dependency audit, artifact patterns and checksums. It requires the
existing Java, Maven, Node, Flutter and Android tools. The output remains local.
Review the successful exact-SHA CI runs, including the iOS simulator, MySQL
recovery and benchmark artifact, alongside the generated checksums.

The candidate is not a signed mobile distribution. Provenance attestations are
created by the manual release workflow after approval. Pages deployment is a
separate manual action. Neither workflow is triggered by this candidate build.

## Public repository settings

After the owner approves publication and the public repository exists, run the ruleset preview with `python3 scripts/configure-github.py OWNER/REPO`. Applying it requires an authenticated GitHub CLI with repository administration access and an explicit `--apply` flag. The script refuses non-public repositories. Main requires a pull request and successful checks. The approval count is zero for a single-maintainer project. Increase it when independent reviewers are available. Release tags are protected against update and deletion.

The workflows use standard GitHub-hosted runners and run only for public repositories. GitHub documents the applicable [runner billing](https://docs.github.com/en/actions/reference/runners/github-hosted-runners), [ruleset availability](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/managing-rulesets-for-a-repository) and [Pages availability](https://docs.github.com/en/pages/getting-started-with-github-pages/configuring-a-publishing-source-for-your-github-pages-site). Check account limits before enabling additional services. Private checkouts can run the local checks.

Enable private vulnerability reporting, Dependabot alerts and GitHub Actions in repository settings. Configure Pages to use Actions. Review the first successful CI run and verify that browser, Android journey and both CodeQL checks have unique names before requiring them. Test a focused pull request and verify the rulesets, release assets and public links after publication.

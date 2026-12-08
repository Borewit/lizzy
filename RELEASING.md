# Releasing Lizzy

A release is made by publishing the draft release on GitHub. Everything else is done by the
[Release workflow](.github/workflows/release.yml).

## Making a release

1. Open the [releases](https://github.com/Borewit/lizzy/releases) of the repository.
   [Release Drafter](.github/workflows/release-drafter.yml) keeps a draft release up to date with every merged pull request.
   Its version follows from the labels of these pull requests: `API change` gives a major release, `enhancement` a minor release,
   anything else a patch release.
2. Check the release notes and the version, edit the draft if needed, and click **Publish release**.
   This creates the tag, like `v4.1.3`, on the latest commit of `main`.
3. The Release workflow starts. If the `maven-central` environment requires an approval, approve the deployment under **Actions**.
   The workflow:
   - builds the tag and runs the tests; the version is taken from the tag;
   - signs the artifacts, uploads them to the Central Portal, and waits up to 2 hours until Maven Central has published them;
   - creates a signed [build provenance attestation](https://docs.github.com/actions/security-for-github-actions/using-artifact-attestations) of the jars;
   - attaches the jars to the GitHub release.
4. When the workflow has finished, the release is on [Maven Central](https://central.sonatype.com/artifact/io.github.borewit/lizzy);
   the search of Maven Central can take a little longer to show it.

Anyone can check that a jar has been built by the Release workflow of this repository:

```shell
gh attestation verify lizzy-4.2.0.jar --repo Borewit/lizzy --signer-workflow Borewit/lizzy/.github/workflows/release.yml
```

### If the workflow fails

The workflow has two jobs: **publish**, which publishes to Maven Central, and **attach**, which attests and attaches the jars.

- If **Check the secrets** fails, its error names the secret which is not set, holds a space or a line break, or is not a private key:
  set that secret again, and use **Re-run all jobs**.
- If **publish** fails before its **Publish to Maven Central** step, nothing has been published: fix the cause and use **Re-run all jobs**,
  or, if the fix has to be in the release itself, delete the GitHub release and its tag, merge the fix, and publish the release again.
- If **publish** fails in **Publish to Maven Central**, check the [deployments on the Central Portal](https://central.sonatype.com/publishing/deployments).
  - No deployment of this version: the step failed before uploading, for instance because of a wrong signing key or token,
    which its log shows. Correct the secret, and re-run the jobs.
    If the log shows the upload had started, or timed out, check the Central Portal again later: it may still show the deployment.
  - A deployment of this version: wait until it has reached a final state.
    - `PUBLISHED`: finish the release without publishing again, see below.
    - `VALIDATED` or `FAILED`: drop the deployment there, and re-run the jobs.
    - `PENDING`, `VALIDATING` or `PUBLISHING`: wait; do not drop it or re-run the jobs, which would publish the same version a second time.
- If **attach** fails, the release is on Maven Central already: use **Re-run failed jobs**.
  This runs only **attach** again, with the jars which **publish** kept before publishing, so the published version is not built or published again.
  A run can be re-run for 30 days, and its jars are kept for 90 days by default, or less if the repository settings say so.
  If the jars of the run have expired, or the run can no longer be re-run, finish the release as below.

To finish a release which Maven Central has published, but whose jars have not been attested or attached:
under **Actions**, open the Release workflow, click **Run workflow**, and choose the tag of the release under **Use workflow from**.
That run builds the tag, does not publish it, and stops unless every jar has the SHA-1 checksum Maven Central has for it.
Then it attests and attaches the jars. The jars are the same in every build of a tag, with the same JDK version.
- A version which Maven Central has published can never be changed or removed: release a new patch version instead.

## One-time setup

Maven Central does not support OIDC trusted publishing, as npm and PyPI do, so the workflow needs a Central Portal token and a signing key.
They are stored as secrets of a GitHub environment, which only a workflow running for a release tag can read.

1. **Central Portal token.** Sign in to the [Central Portal](https://central.sonatype.com/) with the account which owns the
   `io.github.borewit` namespace, open **View Account**, and click **Generate User Token**.
   It gives a username and a password, which are not the ones you sign in with.
2. **Signing key.** Maven Central requires a PGP signature, with a key published on a key server.
   Export the key which signed the earlier releases, or create a new one and publish it with `gpg --keyserver keys.openpgp.org --send-keys <key id>`:
   ```shell
   gpg --armor --export-secret-keys <key id>
   ```
3. **Environment.** In the repository settings, open **Environments** and create `maven-central`.
   - Under **Deployment branches and tags**, choose **Selected branches and tags** and add the tag rule `v*`.
   - Optionally, add yourself under **Required reviewers**, so every release waits for your approval.
   - Add these environment secrets:

     | Secret | Value |
     |---|---|
     | `MAVEN_CENTRAL_USERNAME` | the username of the user token |
     | `MAVEN_CENTRAL_PASSWORD` | the password of the user token |
     | `SIGNING_KEY` | the exported key, including the `BEGIN` and `END` lines |
     | `SIGNING_KEY_PASSWORD` | the passphrase of the key |

   With the GitHub CLI, for instance: `gpg --armor --export-secret-keys <key id> | gh secret set SIGNING_KEY --env maven-central`.

## Publishing from a computer

Publishing without the workflow is still possible, from a clean checkout of the tag.
The exported key has several lines, which a `gradle.properties` file cannot hold, so give it, and the other properties, as environment variables.
Run these commands in Bash: `read -p` works differently in zsh.

```shell
export ORG_GRADLE_PROJECT_mavenCentralUsername='<username of the user token>'
IFS= read -rs -p 'Password of the user token: ' ORG_GRADLE_PROJECT_mavenCentralPassword; echo; export ORG_GRADLE_PROJECT_mavenCentralPassword
export ORG_GRADLE_PROJECT_signingInMemoryKey="$(gpg --armor --export-secret-keys <key id>)"
IFS= read -rs -p 'Passphrase of the key: ' ORG_GRADLE_PROJECT_signingInMemoryKeyPassword; echo; export ORG_GRADLE_PROJECT_signingInMemoryKeyPassword
./gradlew publishAndReleaseToMavenCentral
```

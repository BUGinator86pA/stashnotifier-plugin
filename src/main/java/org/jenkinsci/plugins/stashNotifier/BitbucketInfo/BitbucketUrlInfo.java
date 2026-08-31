package org.jenkinsci.plugins.stashNotifier.BitbucketInfo;

public class BitbucketUrlInfo extends StashUrlInfo {
  private final String projectKey;
  private final String repoSlug;

  public BitbucketUrlInfo(String baseUrl, String commit, String projectKey, String slug) {
    super(baseUrl, commit);

    this.projectKey = projectKey;
    this.repoSlug = slug;
  }

  public String getProjectKey() {
    return projectKey;
  }

  public String getRepoSlug() {
    return repoSlug;
  }
}

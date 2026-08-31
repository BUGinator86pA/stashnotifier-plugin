package org.jenkinsci.plugins.stashNotifier.BitbucketInfo;

public class BitbucketCloudUrlInfo extends BitbucketUrlInfo {
  private final String workspace;

  public BitbucketCloudUrlInfo(String commit, String projectKey, String slug, String workspace ) {
    super("https://api.bitbucket.org", commit, projectKey, slug);

    this.workspace = workspace;
  }

  public String getWorkspace() {
    return workspace;
  }
}

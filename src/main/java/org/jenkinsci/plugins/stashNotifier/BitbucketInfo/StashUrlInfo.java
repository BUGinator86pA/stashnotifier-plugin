package org.jenkinsci.plugins.stashNotifier.BitbucketInfo;

public class StashUrlInfo {
  private final String baseUrl;
  private final String commit;

  public StashUrlInfo(String baseUrl, String commit) {
    this.baseUrl = baseUrl;
    this.commit = commit;
  }

  public String getBaseUrl() {
    return baseUrl;
  }

  public String getCommit() {
    return commit;
  }
}

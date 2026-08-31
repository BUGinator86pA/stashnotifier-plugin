package org.jenkinsci.plugins.stashNotifier;

import org.apache.commons.lang3.StringUtils;
import org.jenkinsci.plugins.stashNotifier.BitbucketInfo.BitbucketCloudUrlInfo;
import org.jenkinsci.plugins.stashNotifier.BitbucketInfo.BitbucketUrlInfo;
import org.jenkinsci.plugins.stashNotifier.BitbucketInfo.StashUrlInfo;

import java.net.URI;

public class BuildStatusUriFactory {
    private BuildStatusUriFactory() {
    }

  public static URI create(StashUrlInfo urlInfo) {
    String tidyBase = StringUtils.removeEnd(urlInfo.getBaseUrl(), "/");

    String uri = String.join("/", tidyBase, "rest/build-status/1.0/commits", urlInfo.getCommit());

    return URI.create(uri);
  }

  public static URI create(BitbucketUrlInfo urlInfo) {
    String tidyBase = StringUtils.removeEnd(urlInfo.getBaseUrl(), "/");
    String uri = String.join("/", tidyBase, "rest/api/latest/projects", urlInfo.getProjectKey(), "repos", urlInfo.getRepoSlug(), "commits", urlInfo.getCommit(), "builds");

    return URI.create(uri);
  }

  public static URI create(BitbucketCloudUrlInfo urlInfo) {
    String tidyBase = StringUtils.removeEnd(urlInfo.getBaseUrl(), "/");
    String uri = String.join("/", tidyBase, "2.0/repositories", urlInfo.getWorkspace(), urlInfo.getRepoSlug(), "commit", urlInfo.getCommit(), "statuses", "build");

        return URI.create(uri);
    }
}

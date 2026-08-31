package org.jenkinsci.plugins.stashNotifier.NotifierSelectors;

import edu.umd.cs.findbugs.annotations.NonNull;
import org.jenkinsci.plugins.stashNotifier.Notifiers.HttpNotifier;
import org.jenkinsci.plugins.stashNotifier.SelectionContext;

public class DefaultHttpNotifierSelector implements HttpNotifierSelector {
  private final HttpNotifier stashHttpNotifier;
  private final HttpNotifier bitbucketHttpNotifier;
  private final HttpNotifier bitbucketCloudHttpNotifier;

  public DefaultHttpNotifierSelector(HttpNotifier stashHttpNotifier, HttpNotifier bitbucketHttpNotifier, HttpNotifier bitbucketCloudHttpNotifier) {
    this.stashHttpNotifier = stashHttpNotifier;
    this.bitbucketHttpNotifier = bitbucketHttpNotifier;
    this.bitbucketCloudHttpNotifier = bitbucketCloudHttpNotifier;
  }

  @Override
  public HttpNotifier select(@NonNull SelectionContext context) {
    if(context.getUseBitbucketCloud()) {
      return bitbucketCloudHttpNotifier;
    }

    if(context.getBitBucketProjectKey() == null || context.getBitBucketProjectKey().isEmpty() || context.getBitBucketProjectSlug() == null || context.getBitBucketProjectSlug().isEmpty())
    {
      return stashHttpNotifier;
    }

    return bitbucketHttpNotifier;
  }
}

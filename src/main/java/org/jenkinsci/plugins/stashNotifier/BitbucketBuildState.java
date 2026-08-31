package org.jenkinsci.plugins.stashNotifier;

/**
 * States communicated to the Bitbucket server.
 */
public enum BitbucketBuildState {
  SUCCESSFUL,
  FAILED,
  INPROGRESS,
  STOPPED
}

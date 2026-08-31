/*
 * Copyright 2013 Georg Gruetter
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.jenkinsci.plugins.stashNotifier;

import com.cloudbees.plugins.credentials.Credentials;
import com.cloudbees.plugins.credentials.CredentialsMatchers;
import com.cloudbees.plugins.credentials.CredentialsProvider;
import com.cloudbees.plugins.credentials.common.CertificateCredentials;
import com.cloudbees.plugins.credentials.common.StandardCredentials;
import com.cloudbees.plugins.credentials.common.StandardListBoxModel;
import com.cloudbees.plugins.credentials.common.UsernamePasswordCredentials;
import com.google.inject.Injector;
import edu.umd.cs.findbugs.annotations.NonNull;
import hudson.Extension;
import hudson.FilePath;
import hudson.Launcher;
import hudson.model.*;
import hudson.plugins.git.Revision;
import hudson.plugins.git.util.BuildData;
import hudson.security.ACL;
import hudson.security.AccessControlled;
import hudson.tasks.BuildStepDescriptor;
import hudson.tasks.BuildStepMonitor;
import hudson.tasks.Notifier;
import hudson.tasks.Publisher;
import hudson.util.FormValidation;
import hudson.util.ListBoxModel;
import jenkins.model.Jenkins;
import jenkins.model.JenkinsLocationConfiguration;
import jenkins.tasks.SimpleBuildStep;
import net.sf.json.JSONObject;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.text.StringEscapeUtils;
import org.jenkinsci.Symbol;
import org.jenkinsci.plugins.displayurlapi.DisplayURLProvider;
import org.jenkinsci.plugins.plaincredentials.StringCredentials;
import org.jenkinsci.plugins.stashNotifier.BitbucketInfo.BitbucketCloudUrlInfo;
import org.jenkinsci.plugins.stashNotifier.BitbucketInfo.BitbucketUrlInfo;
import org.jenkinsci.plugins.stashNotifier.BitbucketInfo.StashUrlInfo;
import org.jenkinsci.plugins.stashNotifier.NotifierSelectors.HttpNotifierSelector;
import org.jenkinsci.plugins.stashNotifier.Notifiers.HttpNotifier;
import org.jenkinsci.plugins.tokenmacro.MacroEvaluationException;
import org.jenkinsci.plugins.tokenmacro.TokenMacro;
import org.kohsuke.stapler.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.inject.Inject;

import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.net.URL;
import java.util.*;


/**
 * Notifies a configured Atlassian Bitbucket server instance of build results
 * through the Bitbucket build API.
 * <p>
 * Only basic authentication is supported at the moment.
 */
public class StashNotifier extends Notifier implements SimpleBuildStep {

    private static final Logger LOGGER = LoggerFactory.getLogger(StashNotifier.class);

  // attributes --------------------------------------------------------------

  /**
   * if true, we don't need the baseUrl because the cloud URL is always the same
   */
  private boolean useBitbucketCloud;

  /**
   * base url of Bitbucket server, e. g. <a href="http://localhost:7990"></a>.
   */
  private String bitbucketServerBaseUrl;

  /**
   * workspace in bitbucket cloud
   */
  private String bitbucketWorkspace;

    /**
     * The id of the credentials to use.
     */
    private String credentialsId;

    /**
     * if true, ignore exception thrown in case of an unverified SSL peer.
     */
    private boolean ignoreUnverifiedSSLPeer;

    /**
     * specify the commit from config
     */
    private String commitSha1;

    /**
     * specify a specific build state to be pushed.
     * If null, the current build result will be used.
     */
  private BitbucketBuildState bitbucketBuildStatus;

  private String buildStatusString;

    /**
     * specify a build name to be included in the Bitbucket notification.
     * If null, the usual full project name will be used.
     */
  private String bitbucketBuildName;

    /**
     * specify a build url to be included in the Bitbucket notification.
     * If null, the usual url of the build will be used.
     */
    private String buildUrl;

    /**
     * if true, the build number is included in the Bitbucket notification.
     */
    private boolean includeBuildNumberInKey;

    /**
   * specify Bitbucket project key
     */
  private String bitbucketProjectKey;

    /**
   * specify Bitbucket repository slug
     */
  private String bitbucketRepositorySlug;

  /**
   * specify Jenkins project key manually
   */
  private String jenkinsProjectKey;

  /**
   * append parent Jenkins project key to key formation
   */
  private boolean prependJenkinsParentProjectKey;

    /**
     * whether to send INPROGRESS notification at the build start
     */
  private boolean disableInProgressNotification;

    /**
     * whether to consider UNSTABLE builds as failures or success
     */
    private boolean considerUnstableAsSuccess;

  private final JenkinsLocationConfiguration globalConfig;

    /**
     * gives us the desired {@link HttpNotifier}. Transient because
     * we resolve this at runtime rather than serializing.
     */
    private transient HttpNotifierSelector httpNotifierSelector;

// public members ----------------------------------------------------------

    @Override
    public BuildStepMonitor getRequiredMonitorService() {
        return BuildStepMonitor.NONE;
    }

    StashNotifier(
          String bitbucketServerBaseUrl,
          String bitbucketWorkspace,
            String credentialsId,
          String bitbucketProjectKey,
          String bitbucketRepositorySlug,
            boolean ignoreUnverifiedSSLPeer,
            String commitSha1,
            String buildStatus,
          String bitbucketBuildName,
            String buildUrl,
            boolean includeBuildNumberInKey,
          String jenkinsProjectKey,
          boolean prependJenkinsParentProjectKey,
          boolean disableInProgressNotification,
            boolean considerUnstableAsSuccess,
            JenkinsLocationConfiguration globalConfig
    ) {
        this.globalConfig = globalConfig;
    setBitbucketServerBaseUrl(bitbucketServerBaseUrl);
    setBitbucketWorkspace(bitbucketWorkspace);
        setCredentialsId(credentialsId);
    setBitbucketProjectKey(bitbucketProjectKey);
    setBitbucketRepositorySlug(bitbucketRepositorySlug);
        setIgnoreUnverifiedSSLPeer(ignoreUnverifiedSSLPeer);
        setCommitSha1(commitSha1);
        setBuildStatus(buildStatus);
    setBitbucketBuildName(bitbucketBuildName);
        setBuildUrl(buildUrl);
        setIncludeBuildNumberInKey(includeBuildNumberInKey);
    setJenkinsProjectKey(jenkinsProjectKey);
    setPrependJenkinsParentProjectKey(prependJenkinsParentProjectKey);
    setDisableInProgressNotification(disableInProgressNotification);
        setConsiderUnstableAsSuccess(considerUnstableAsSuccess);
    }

    @DataBoundConstructor
    public StashNotifier() {
        this.globalConfig = JenkinsLocationConfiguration.get();
    }

  public boolean getUseBitbucketCloud() {
    return useBitbucketCloud;
    }

    @DataBoundSetter
  public void setUseBitbucketCloud(boolean useBitbucketCloud) {
    this.useBitbucketCloud = useBitbucketCloud;
  }

  public String getBitbucketServerBaseUrl() {
    return bitbucketServerBaseUrl;
  }

  @DataBoundSetter
  public void setBitbucketServerBaseUrl(String bitbucketServerBaseUrl) {
    this.bitbucketServerBaseUrl = StringUtils.trimToNull(StringUtils.stripEnd(bitbucketServerBaseUrl, "/"));
  }

  public String getBitbucketWorkspace() {
    return bitbucketWorkspace;
  }

  @DataBoundSetter
  public void setBitbucketWorkspace(String bitbucketWorkspace) {
    this.bitbucketWorkspace = StringUtils.trimToNull(bitbucketWorkspace);
    }

    public String getCredentialsId() {
        return credentialsId;
    }

    @DataBoundSetter
    public void setCredentialsId(String credentialsId) {
    this.credentialsId = StringUtils.trimToNull(credentialsId);
    }

  public boolean getIgnoreUnverifiedSSLPeer() {
        return ignoreUnverifiedSSLPeer;
    }

    @DataBoundSetter
    public void setIgnoreUnverifiedSSLPeer(boolean ignoreUnverifiedSSLPeer) {
        this.ignoreUnverifiedSSLPeer = ignoreUnverifiedSSLPeer;
    }

    public String getCommitSha1() {
        return commitSha1;
    }

    @DataBoundSetter
    public void setCommitSha1(String commitSha1) {
    this.commitSha1 = StringUtils.trimToNull(commitSha1);
    }

  public BitbucketBuildState getBuildStatus() {
    return bitbucketBuildStatus;
    }

    @DataBoundSetter
    public void setBuildStatus(Object buildStatus) {
    if (buildStatus instanceof BitbucketBuildState) {
      this.bitbucketBuildStatus = (BitbucketBuildState) buildStatus;
      setBuildStatusString((BitbucketBuildState) buildStatus);
        } else if (buildStatus instanceof String) {
            try {
        this.bitbucketBuildStatus = BitbucketBuildState.valueOf((String) buildStatus);
        setBuildStatusString((String) buildStatus);
            } catch (Exception e) {
                // ignore unknown or null values
            }
        }
    }

  protected void setBuildStatusString(String buildStatusString) {
    this.buildStatusString = StringUtils.trimToNull(buildStatusString);
  }

  protected void setBuildStatusString(BitbucketBuildState buildStatus) {
    this.buildStatusString = buildStatus.toString();
  }

  public String getBitbucketBuildName() {
    return bitbucketBuildName;
    }

    @DataBoundSetter
  public void setBitbucketBuildName(String bitbucketBuildName) {
    this.bitbucketBuildName = StringUtils.trimToNull(bitbucketBuildName);
    }

    public String getBuildUrl() {
        return buildUrl;
    }

    @DataBoundSetter
    public void setBuildUrl(String buildUrl) {
    this.buildUrl = StringUtils.trimToNull(buildUrl);
    }

  public boolean getIncludeBuildNumberInKey() {
        return includeBuildNumberInKey;
    }

    @DataBoundSetter
    public void setIncludeBuildNumberInKey(boolean includeBuildNumberInKey) {
        this.includeBuildNumberInKey = includeBuildNumberInKey;
    }

  public String getBitbucketProjectKey() {
    return bitbucketProjectKey;
    }

    @DataBoundSetter
  public void setBitbucketProjectKey(String bitbucketProjectKey) {
    this.bitbucketProjectKey = StringUtils.trimToNull(bitbucketProjectKey);
    }

  public String getBitbucketRepositorySlug() {
    return bitbucketRepositorySlug;
    }

    @DataBoundSetter
  public void setBitbucketRepositorySlug(String repositorySlug) {
    this.bitbucketRepositorySlug = StringUtils.trimToNull(repositorySlug);
    }

  public String getJenkinsProjectKey() {
    return jenkinsProjectKey;
    }

    @DataBoundSetter
  public void setJenkinsProjectKey(String jenkinsProjectKey) {
    this.jenkinsProjectKey = StringUtils.trimToNull(jenkinsProjectKey);
    }

  public boolean getPrependJenkinsParentProjectKey() {
    return prependJenkinsParentProjectKey;
  }

  @DataBoundSetter
  public void setPrependJenkinsParentProjectKey(boolean prependJenkinsParentProjectKey) {
    this.prependJenkinsParentProjectKey = prependJenkinsParentProjectKey;
  }

  public boolean getDisableInProgressNotification() {
      return disableInProgressNotification;
  }

  @DataBoundSetter
  public void setDisableInProgressNotification(boolean disableInProgressNotification) {
    this.disableInProgressNotification = disableInProgressNotification;
  }

  public boolean getConsiderUnstableAsSuccess() {
        return considerUnstableAsSuccess;
    }

    @DataBoundSetter
    public void setConsiderUnstableAsSuccess(boolean considerUnstableAsSuccess) {
        this.considerUnstableAsSuccess = considerUnstableAsSuccess;
    }

    @Inject
    void setHttpNotifierSelector(HttpNotifierSelector httpNotifierSelector) {
        this.httpNotifierSelector = httpNotifierSelector;
    }

    HttpNotifierSelector getHttpNotifierSelector() {
        if (httpNotifierSelector == null) {
            Jenkins jenkins = Jenkins.get();
            Injector injector = jenkins.getInjector();
            if (injector != null) {
                injector.injectMembers(this);
            }
        }
        return httpNotifierSelector;
    }

    @Override
    public boolean prebuild(AbstractBuild<?, ?> build, BuildListener listener) {
    return getDisableInProgressNotification() || processJenkinsEvent(build, null, listener, BitbucketBuildState.INPROGRESS);
    }

    @Override
  public boolean perform(AbstractBuild<?, ?> build, Launcher launcher, BuildListener listener) {
    return perform(build, null, listener, getDisableInProgressNotification());
    }

    @Override
    public void perform(@NonNull Run<?, ?> run,
                      @NonNull FilePath workspace,
                      @NonNull Launcher launcher,
                        @NonNull TaskListener listener) {
    if (!perform(run, workspace, listener, false)) {
            run.setResult(Result.FAILURE);
        }
    }

  private boolean perform(@NonNull Run<?, ?> run,
                          FilePath workspace,
                          @NonNull TaskListener listener,
                            boolean disableInProgress) {
    BitbucketBuildState state;

        PrintStream logger = listener.getLogger();

        Result buildResult = run.getResult();
        if (buildResult == null && disableInProgress) {
            return true;
        } else if (buildResult == null) {
      state = BitbucketBuildState.INPROGRESS;
        } else if (buildResult == Result.SUCCESS) {
      state = BitbucketBuildState.SUCCESSFUL;
    } else if (buildResult == Result.UNSTABLE && getConsiderUnstableAsSuccess()) {
            logger.println("UNSTABLE reported to Bitbucket as SUCCESSFUL");
      state = BitbucketBuildState.SUCCESSFUL;
    } else if (buildResult == Result.ABORTED) {
      if(getUseBitbucketCloud()) {
        state = BitbucketBuildState.STOPPED;
      } else {
        state = BitbucketBuildState.FAILED;
      }
        } else if (buildResult.equals(Result.NOT_BUILT)) {
            logger.println("NOT BUILT");
            return true;
        } else {
      state = BitbucketBuildState.FAILED;
        }

        return processJenkinsEvent(run, null, listener, state);
    }

    /**
     * Provide a fallback for getting the instance's root URL
     *
     * @return Root URL contained in the global config
     */
  private String getJenkinsRootUrl() {
        Jenkins instance = Jenkins.get();

        return (instance.getRootUrl() != null) ? instance.getRootUrl() : globalConfig.getUrl();
    }

    /**
     * Processes the Jenkins events triggered before and after the run and
     * initiates the Bitbucket notification.
     *
     * @param run       the run to notify Bitbucket of
     * @param workspace the workspace of a non-AbstractBuild build
     * @param listener  the Jenkins build listener
     * @param state     the state of the build (in progress, success, failed)
     * @return always true in order not to abort the Job in case of
     * notification failures
     */
  private boolean processJenkinsEvent(final Run<?, ?> run, final FilePath workspace, @NonNull final TaskListener listener, final BitbucketBuildState state) {
        PrintStream logger = listener.getLogger();

        // Exit if Jenkins root URL is not configured. Bitbucket run API
        // requires valid link to run in CI system.
    if (getJenkinsRootUrl() == null) {
            logger.println("Cannot notify Bitbucket! (Jenkins Root URL not configured)");
            return true;
        }

        Collection<String> commitSha1s = lookupCommitSha1s(run, workspace, listener);
        for (String commitSha1 : commitSha1s) {
            try {
        NotificationResult result = notifyBitbucket(logger, run, commitSha1, listener, state);

        if (result.getSuccess()) {
                    logger.println("Notified Bitbucket for commit with id " + commitSha1);
                } else {
          logger.println("Failed to notify Bitbucket for commit " + commitSha1 + " (" + result.getMessage() + ")");
                }
            } catch (Exception e) {
        logger.println("Caught exception while notifying Bitbucket with id " + commitSha1);
                LOGGER.error("{} failed to notify Bitbucket for {}", idOf(run), commitSha1, e);
            }
        }
        if (commitSha1s.isEmpty()) {
            logger.println("found no commit info");
        }
        return true;
    }

  protected Collection<String> lookupCommitSha1s(@SuppressWarnings("rawtypes") Run run, FilePath workspace, TaskListener listener) {
    if (getCommitSha1() != null) {
            PrintStream logger = listener.getLogger();

            try {
                if (run instanceof AbstractBuild) {
          return Collections.singletonList(TokenMacro.expandAll((AbstractBuild<?, ?>) run, listener, getCommitSha1()));
                } else {
          return Collections.singletonList(TokenMacro.expandAll(run, workspace, listener, getCommitSha1()));
                }
            } catch (IOException | InterruptedException | MacroEvaluationException e) {
                logger.println("Unable to expand commit SHA value");
                LOGGER.error("{} unable to expand commit SHA value", idOf(run), e);
                return Collections.emptyList();
            }
        }

        // Use a set to remove duplicates
        Collection<String> sha1s = new HashSet<>();
        // MultiSCM may add multiple BuildData actions for each SCM, but we are covered in any case
        for (BuildData buildData : run.getActions(BuildData.class)) {
            // get the sha1 of the commit that was built
            Revision lastBuiltRevision = buildData.getLastBuiltRevision();
            if (lastBuiltRevision == null) {
                continue;
            }
            String lastBuiltSha1 = lastBuiltRevision.getSha1String();

            // Should never be null, but may be blank
            if (!lastBuiltSha1.isEmpty()) {
                sha1s.add(lastBuiltSha1);
            }

            // This might be different than the lastBuiltSha1 if using "Merge before run"
            String markedSha1 = buildData.lastBuild.getMarked().getSha1String();

            // Should never be null, but may be blank
            if (!markedSha1.isEmpty()) {
                sha1s.add(markedSha1);
            }
        }
        return sha1s;
    }

    @Override
    public DescriptorImpl getDescriptor() {
        // see Descriptor javadoc for more about what a descriptor is.
        return (DescriptorImpl) super.getDescriptor();
    }

    @Symbol({"notifyBitbucket", "notifyStash"})
    @Extension
  public static final class DescriptorImpl extends BuildStepDescriptor<Publisher> {

        /**
         * To persist global configuration information,
         * simply store it in a field and call save().
         * <p>
         * <p>
         * If you don't want fields to be persisted, use <tt>transient</tt>.
         */

    private String bitbucketRootUrl;
        private String credentialsId;
    private boolean useBitbucketCloud;
    private boolean considerUnstableAsSuccess;
    private boolean disableInProgressNotification;
        private boolean ignoreUnverifiedSsl;
        private boolean includeBuildNumberInKey;
    private boolean prependJenkinsParentProjectKey;

        public DescriptorImpl() {
            this(true);
        }

    DescriptorImpl(boolean load) {
            if (load) load();
        }

    public boolean getUseBitbucketCloud() {
      return useBitbucketCloud;
            }

    @DataBoundSetter
    public void setUseBitbucketCloud(boolean useBitbucketCloud) {
      this.useBitbucketCloud = useBitbucketCloud;
        }

        public boolean getConsiderUnstableAsSuccess() {
            return considerUnstableAsSuccess;
        }

        @DataBoundSetter
        public void setConsiderUnstableAsSuccess(boolean considerUnstableAsSuccess) {
            this.considerUnstableAsSuccess = considerUnstableAsSuccess;
        }

        public String getCredentialsId() {
            return credentialsId;
        }

        @DataBoundSetter
        public void setCredentialsId(String credentialsId) {
            this.credentialsId = StringUtils.trimToNull(credentialsId);
        }

    public boolean getDisableInProgressNotification() {
      return disableInProgressNotification;
        }

        @DataBoundSetter
    public void setDisableInProgressNotification(boolean disableInProgressNotification) {
      this.disableInProgressNotification = disableInProgressNotification;
        }

    public boolean getIgnoreUnverifiedSsl() {
            return ignoreUnverifiedSsl;
        }

        @DataBoundSetter
        public void setIgnoreUnverifiedSsl(boolean ignoreUnverifiedSsl) {
            this.ignoreUnverifiedSsl = ignoreUnverifiedSsl;
        }

    public boolean getIncludeBuildNumberInKey() {
            return includeBuildNumberInKey;
        }

        @DataBoundSetter
        public void setIncludeBuildNumberInKey(boolean includeBuildNumberInKey) {
            this.includeBuildNumberInKey = includeBuildNumberInKey;
        }

    public boolean getPrependJenkinsParentProjectKey() {
      return prependJenkinsParentProjectKey;
        }

        @DataBoundSetter
    public void setPrependJenkinsParentProjectKey(boolean prependJenkinsParentProjectKey) {
      this.prependJenkinsParentProjectKey = prependJenkinsParentProjectKey;
        }

    public String getBitbucketRootUrl() {
      return bitbucketRootUrl;
        }

        @DataBoundSetter
    public void setBitbucketRootUrl(String bitbucketRootUrl) {
      this.bitbucketRootUrl = StringUtils.trimToNull(bitbucketRootUrl);
        }

        public FormValidation doCheckCredentialsId(@QueryParameter String value, @AncestorInPath Item project) {
            if (project != null && StringUtils.isBlank(value) && StringUtils.isBlank(credentialsId)) {
                return FormValidation.error("Please specify the credentials to use");
            } else {
                return FormValidation.ok();
            }
        }

    public FormValidation doCheckBitbucketServerBaseUrl(@QueryParameter String value, @QueryParameter boolean useBitbucketCloud) {
      if(useBitbucketCloud) {
        return FormValidation.ok();
      }
            // calculate effective url from global and local config
      String url = StringUtils.trimToNull(value);
      if (url == null ) {
        url = getBitbucketRootUrl() != null ? StringUtils.trimToNull(getBitbucketRootUrl()) : null;
            }

      if (url == null) {
        return FormValidation.error("Please specify a valid URL here or in the global configuration");
            } else {
                try {
                    new URL(url);
                    return FormValidation.ok();
                } catch (Exception e) {
          return FormValidation.error("Please specify a valid URL here or in the global configuration!");
        }
      }
    }

    public ListBoxModel doFillCredentialsIdItems(@AncestorInPath Item project, @QueryParameter String credentialsId) {
      final StandardListBoxModel result = new StandardListBoxModel();
      final AccessControlled accessControlled = (project == null ? Jenkins.get() : project);

      if (!accessControlled.hasPermission(Item.CONFIGURE)) {
        return result.includeCurrentValue(credentialsId);
      }

      if (project != null) {
        return result.includeEmptyValue()
          .includeMatchingAs(ACL.SYSTEM2,
            project,
            StandardCredentials.class,
            Collections.emptyList(),
            new StashCredentialMatcher())
          .includeCurrentValue(credentialsId);
      } else {
        return result.includeEmptyValue()
          .includeMatchingAs(ACL.SYSTEM2,
            Jenkins.get(),
            StandardCredentials.class,
            Collections.emptyList(),
            new StashCredentialMatcher())
          .includeCurrentValue(credentialsId);
      }
            }

    public ListBoxModel doFillBuildStatusItems(@AncestorInPath Item project, @QueryParameter String buildStatus) {
      ListBoxModel result = new ListBoxModel();

      result.add("<automatic>", "");
      result.add(BitbucketBuildState.SUCCESSFUL.toString(), BitbucketBuildState.SUCCESSFUL.toString());
      result.add(BitbucketBuildState.INPROGRESS.toString(), BitbucketBuildState.INPROGRESS.toString());
      result.add(BitbucketBuildState.FAILED.toString(), BitbucketBuildState.FAILED.toString());
      result.add(BitbucketBuildState.STOPPED.toString(), BitbucketBuildState.STOPPED.toString());

      return result;
        }

        @Override
        public boolean isApplicable(Class<? extends AbstractProject> aClass) {
            return true;
        }

        @NonNull
        @Override
        public String getDisplayName() {
            return "Notify Bitbucket Instance";
        }

        @Override
        public boolean configure(
                StaplerRequest req,
                JSONObject formData) {

            this.considerUnstableAsSuccess = false;
            this.credentialsId = null;
            this.disableInProgressNotification = false;
            this.ignoreUnverifiedSsl = false;
            this.includeBuildNumberInKey = false;
            this.prependJenkinsParentProjectKey = false;
            this.bitbucketRootUrl = null;

            req.bindJSON(this, formData);

            save();

            return true;
        }
    }

    // non-public members ------------------------------------------------------

    /**
     * Notifies the configured Bitbucket server by POSTing the run results
     * to the Bitbucket run API.
     *
     * @param logger     the logger to use
     * @param run        the run to notify Bitbucket of
     * @param commitSha1 the SHA1 of the run commit
     * @param listener   the run listener for logging
     * @param state      the state of the build as defined by the Bitbucket API.
     */
  protected NotificationResult notifyBitbucket(final PrintStream logger, final Run<?, ?> run, final String commitSha1,
          final TaskListener listener, final BitbucketBuildState state) {

    Credentials usernamePasswordCredentials = getCredentials(UsernamePasswordCredentials.class, run.getParent());
    Credentials stringCredentials = getCredentials(StringCredentials.class, run.getParent());

    URI uri;

    if(getUseBitbucketCloud()) {
      uri = BuildStatusUriFactory.create(new BitbucketCloudUrlInfo(commitSha1, null, getBitbucketRepositorySlug(), getBitbucketWorkspace()));
    } else {
      String bitbucketURL = expandBitbucketURL(run, listener);
      if(getBitbucketProjectKey() != null && getBitbucketRepositorySlug() != null) {
        uri = BuildStatusUriFactory.create(new BitbucketUrlInfo(bitbucketURL, commitSha1, getBitbucketProjectKey(), getBitbucketRepositorySlug()));
      }
      else {
        uri = BuildStatusUriFactory.create(new StashUrlInfo(bitbucketURL, commitSha1));
      }
    }

    BuildInformation buildInformation = new BuildInformation(run.getId(), run.getDuration(),
                                            getPushedBuildStatus(state), getBuildKey(run, listener), getBuildUrl(run),
      getBitbucketBuildName(run), getBuildDescription(run, state));

    NotificationSettings settings = new NotificationSettings(getUseBitbucketCloud(), getIgnoreUnverifiedSSLPeer(),
                stringCredentials != null ? stringCredentials : usernamePasswordCredentials
        );

    NotificationContext context = new NotificationContext(logger, run.getExternalizableId(), buildInformation);

    HttpNotifier notifier = getHttpNotifierSelector().select(new SelectionContext(run.getParent().getFullName(), getUseBitbucketCloud(), getBitbucketProjectKey(), getBitbucketRepositorySlug()));

    return notifier.send(uri, settings, context);
    }

    /**
     * A helper method to obtain the configured credentials.
     *
     * @param clazz   The type of {@link com.cloudbees.plugins.credentials.Credentials} to return.
     * @param project The hierarchical project context within which the credentials are searched for.
     * @return The first credentials of the given type that are found within the project hierarchy, or null otherwise.
     */
    private <T extends Credentials> T getCredentials(final Class<T> clazz, final Item project) {
        T credentials = null;

        if (clazz == CertificateCredentials.class) {
            return null;
        }

        String credentialsId = getCredentialsId();
        if (StringUtils.isNotBlank(credentialsId) && clazz != null && project != null) {
            credentials = CredentialsMatchers.firstOrNull(
              CredentialsProvider.lookupCredentialsInItem(clazz, project, ACL.SYSTEM2, new ArrayList<>()),
                    CredentialsMatchers.withId(credentialsId));
        }

        if (credentials == null) {
            DescriptorImpl descriptor = getDescriptor();
            if (StringUtils.isBlank(credentialsId) && descriptor != null) {
                credentialsId = descriptor.getCredentialsId();
            }
            if (StringUtils.isNotBlank(credentialsId) && clazz != null && project != null) {
                credentials = CredentialsMatchers.firstOrNull(
                        CredentialsProvider.lookupCredentials(clazz, Jenkins.get(), ACL.SYSTEM, new ArrayList<>()),
                        CredentialsMatchers.withId(credentialsId));
            }
        }

        return credentials;
    }

    /**
     * Return the old-fashion build key
     *
     * @param run the run to notify Bitbucket of
     * @return default build key
     */
    private String getDefaultBuildKey(final Run<?, ?> run) {
        StringBuilder key = new StringBuilder();

        key.append(run.getParent().getName());
    if (getIncludeBuildNumberInKey() || getDescriptor().getIncludeBuildNumberInKey()) {
            key.append('-').append(run.getNumber());
        }
    key.append('-').append(getJenkinsRootUrl());

    if (getBitbucketBuildName() != null && !getBitbucketBuildName().trim().isEmpty()) {
      key.append('-').append(getBitbucketBuildName());
        }

        return key.toString();
    }

    /**
     * Returns the run key used in the Bitbucket notification. Includes the
     * run number depending on the user setting.
     *
     * @param run the run to notify Bitbucket of
     * @return the run key for the Bitbucket notification
     */
  protected String getBuildKey(final Run<?, ?> run, TaskListener listener) {
        StringBuilder key = new StringBuilder();

    if (getPrependJenkinsParentProjectKey() || getDescriptor().getPrependJenkinsParentProjectKey()) {
      ItemGroup parent = run.getParent().getParent();
      if(parent != null)
      {
          key.append(parent.getFullName()).append('-');
            }
        }

    if (getJenkinsProjectKey() != null && !getJenkinsProjectKey().trim().isEmpty()) {
            PrintStream logger = listener.getLogger();
            try {
                if (!(run instanceof AbstractBuild<?, ?>)) {
          key.append(TokenMacro.expandAll(run, new FilePath(run.getRootDir()), listener, getJenkinsProjectKey()));
                } else {
          key.append(TokenMacro.expandAll((AbstractBuild<?, ?>) run, listener, getJenkinsProjectKey()));
                }
            } catch (IOException | InterruptedException | MacroEvaluationException ioe) {
                logger.println("Cannot expand build key from parameter. Processing with default build key");
                LOGGER.error("{} cannot expand build key from parameter - using default", idOf(run), ioe);
                key.append(getDefaultBuildKey(run));
            }
        } else {
            key.append(getDefaultBuildKey(run));
        }

    return StringEscapeUtils.escapeEcmaScript(key.toString());
    }

    /**
   * Returns the description of the run used for the Bitbucket notification.
   * Uses the run description provided by the Jenkins job, if available.
     *
   * @param run   the run to be described
   * @param state the state of the run
   * @return the description of the run
     */
  protected String getBuildDescription(final Run<?, ?> run, final BitbucketBuildState state) {
    String runDescription = run.getDescription();

    if (runDescription != null && !runDescription.trim().isEmpty()) {
      return runDescription;
        } else {
      switch (state) {
        case INPROGRESS:
          return "building on Jenkins @ " + getJenkinsRootUrl();
        default:
          return "built by Jenkins @ " + getJenkinsRootUrl();
      }
        }
    }

    /**
     * Returns the build url to be pushed. This will select the specifically overwritten build url
     * or get the build url from the {@link DisplayURLProvider}.
     *
     * @param run the run to notify Bitbucket of
     * @return the url of the run
     */
    protected String getBuildUrl(final Run<?, ?> run) {
        if (buildUrl != null && !buildUrl.trim().isEmpty()) {
            return buildUrl;
        } else {
            return DisplayURLProvider.get().getRunURL(run);
        }
    }

    /**
   * Returns the build name to be pushed. This will select the specifically overwritten build name
   * or get the build name from the {@link Run}.
     *
   * @param run the run to notify Bitbucket of
   * @return the name of the run
     */
  protected String getBitbucketBuildName(final Run<?, ?> run) {
    if (getBitbucketBuildName() != null && !getBitbucketBuildName().trim().isEmpty()) {
      return getBitbucketBuildName();
    } else {
      return run.getFullDisplayName();
    }
  }

  /**
   * Returns the build state to be pushed. This will select the specifically overwritten build state
   * or the current build state else.
   *
   * @param currentBuildStatus the state of the current build
   * @return the current build status
   */
  protected BitbucketBuildState getPushedBuildStatus(BitbucketBuildState currentBuildStatus) {
    if (getBuildStatus() != null) {
      return getBuildStatus();
    } else {
      return currentBuildStatus;
    }
  }

  private String expandBitbucketURL(Run<?, ?> run, final TaskListener listener) {
    String url = getBitbucketServerBaseUrl();
    DescriptorImpl descriptor = getDescriptor();
    if (url == null || url.isEmpty()) {
      url = descriptor.getBitbucketRootUrl();
    }

    try {
      if (!(run instanceof AbstractBuild<?, ?>)) {
          url = TokenMacro.expandAll(run, new FilePath(run.getRootDir()), listener, url);
        } else {
          url = TokenMacro.expandAll((AbstractBuild<?, ?>) run, listener, url);
            }

    } catch (IOException | InterruptedException | MacroEvaluationException ex) {
      PrintStream logger = listener.getLogger();
      logger.println("Unable to expand Bitbucket server URL");
      LOGGER.error("{} unable to expand Bitbucket server URL", idOf(run), ex);
        }
    return url;
  }

  private static String idOf(Run<?, ?> run) {
    return run != null ? run.getExternalizableId() : "(absent run)";
    }
}

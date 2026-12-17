package com.engperf.adapter.outbound.ado;

import java.util.regex.Pattern;

/**
 * The test merge Azure DevOps builds for an open pull request ({@code refs/pull/<n>/merge}):
 * recreated on every push to the PR to check conflicts and run the validation build, almost never
 * reaches a real branch, and carries the PR author as author — so counting it inflates the author's
 * commits and dilutes the AI share. The completion merge ("Merged PR <n>: ...") is real work and
 * does not match.
 */
final class PullRequestTestMerge {

  private static final Pattern FIRST_LINE =
      Pattern.compile("^Merge pull request \\d+ from \\S+ into \\S+$");

  private PullRequestTestMerge() {}

  static boolean is(String message) {
    String text = message == null ? "" : message;
    int nl = text.indexOf('\n');
    return FIRST_LINE.matcher((nl < 0 ? text : text.substring(0, nl)).strip()).matches();
  }
}

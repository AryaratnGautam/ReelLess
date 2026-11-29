(function () {
  /**
   * Optional manual override if you use a custom domain or preview locally.
   * When left empty, owner & repo are detected automatically from *.github.io/<repo>/.
   */
  var CONFIG = {
    GITHUB_OWNER: "",
    GITHUB_REPO: ""
  };

  function detectRepoFromLocation() {
    if (CONFIG.GITHUB_OWNER && CONFIG.GITHUB_REPO) {
      return { owner: CONFIG.GITHUB_OWNER, repo: CONFIG.GITHUB_REPO };
    }

    var host = window.location.hostname || "";
    var pathParts = (window.location.pathname || "/")
      .split("/")
      .filter(Boolean);

    if (host.endsWith(".github.io")) {
      var owner = host.replace(/\.github\.io$/, "");
      var repo = pathParts.length > 0 ? pathParts[0] : owner + ".github.io";
      return { owner: owner, repo: repo };
    }

    return null;
  }

  function formatBytes(bytes) {
    if (!bytes || bytes <= 0) return "—";
    var mb = bytes / (1024 * 1024);
    return mb.toFixed(1) + " MB";
  }

  function formatDate(isoString) {
    if (!isoString) return "—";
    var date = new Date(isoString);
    if (isNaN(date.getTime())) return "—";
    return date.toLocaleDateString(undefined, {
      year: "numeric",
      month: "short",
      day: "numeric"
    });
  }

  function setRepoLinks(owner, repo) {
    var repoUrl = "https://github.com/" + owner + "/" + repo;
    var releasesUrl = repoUrl + "/releases";

    var allReleasesBtn = document.getElementById("all-releases-btn");
    var navReleases = document.getElementById("nav-releases-link");
    var footerRepo = document.getElementById("footer-repo-link");
    var footerReleases = document.getElementById("footer-releases-link");

    if (allReleasesBtn) allReleasesBtn.href = releasesUrl;
    if (navReleases) {
      navReleases.href = releasesUrl;
      navReleases.target = "_blank";
      navReleases.rel = "noopener noreferrer";
    }
    if (footerRepo) footerRepo.href = repoUrl;
    if (footerReleases) footerReleases.href = releasesUrl;
  }

  function applyPendingState(message, title, releasesUrl) {
    var statusText = document.getElementById("release-status-text");
    var releaseTitle = document.getElementById("release-title");
    var releaseBadge = document.getElementById("release-badge");
    var downloadBtn = document.getElementById("download-apk-btn");
    var downloadLabel = document.getElementById("download-apk-label");

    if (statusText) statusText.textContent = message;
    if (releaseTitle) releaseTitle.textContent = title;
    if (releaseBadge) {
      releaseBadge.textContent = "Awaiting Release";
      releaseBadge.classList.add("pending");
    }
    if (downloadBtn && releasesUrl) {
      downloadBtn.href = releasesUrl;
      downloadBtn.target = "_blank";
      downloadBtn.rel = "noopener noreferrer";
    }
    if (downloadLabel) {
      downloadLabel.textContent = "Open Releases Page";
    }
  }

  function applyReleaseData(release, apkAsset, releasesUrl) {
    var downloadBtn = document.getElementById("download-apk-btn");
    var downloadLabel = document.getElementById("download-apk-label");
    var statusText = document.getElementById("release-status-text");
    var releaseTitle = document.getElementById("release-title");
    var releaseBadge = document.getElementById("release-badge");
    var releaseFile = document.getElementById("release-file");
    var releaseVersion = document.getElementById("release-version");
    var releaseSize = document.getElementById("release-size");
    var releaseDate = document.getElementById("release-date");
    var releaseNotes = document.getElementById("release-notes");

    var tag = release.tag_name || release.name || "Latest";
    var sizeText = formatBytes(apkAsset.size);
    var publishedText = formatDate(release.published_at || release.created_at);

    if (downloadBtn) {
      downloadBtn.href = apkAsset.browser_download_url;
      downloadBtn.setAttribute("download", apkAsset.name);
      downloadBtn.removeAttribute("target");
    }
    if (downloadLabel) {
      downloadLabel.textContent = "Download APK (" + tag + ")";
    }
    if (statusText) {
      statusText.textContent = apkAsset.name + " • " + sizeText + " • Ready to download";
    }
    if (releaseTitle) {
      releaseTitle.textContent = release.name || ("ReelLess " + tag);
    }
    if (releaseBadge) {
      releaseBadge.textContent = release.prerelease ? "Pre-release" : "Latest Release";
      releaseBadge.classList.remove("pending");
    }
    if (releaseFile) releaseFile.textContent = apkAsset.name;
    if (releaseVersion) releaseVersion.textContent = tag;
    if (releaseSize) releaseSize.textContent = sizeText;
    if (releaseDate) releaseDate.textContent = publishedText;
    if (releaseNotes) {
      var rawNotes = (release.body || "").trim();
      releaseNotes.textContent = rawNotes
        ? rawNotes.slice(0, 420) + (rawNotes.length > 420 ? "…" : "")
        : "Signed debug APK packaged from the ReelLess Android repository. Tap Download APK to save and install.";
    }
    if (releasesUrl) {
      var allReleasesBtn = document.getElementById("all-releases-btn");
      if (allReleasesBtn) allReleasesBtn.href = releasesUrl;
    }
  }

  function findReleaseWithApk(releases) {
    if (!Array.isArray(releases)) return null;
    for (var i = 0; i < releases.length; i++) {
      var rel = releases[i];
      if (!rel || rel.draft || !Array.isArray(rel.assets)) continue;
      var apk = rel.assets.find(function (asset) {
        return asset && typeof asset.name === "string" && asset.name.toLowerCase().endsWith(".apk");
      });
      if (apk) return { release: rel, apk: apk };
    }
    return null;
  }

  function loadLatestRelease() {
    var repoInfo = detectRepoFromLocation();
    if (!repoInfo) {
      applyPendingState(
        "Host on GitHub Pages (<user>.github.io/<repo>) to auto-link your APK release.",
        "GitHub Pages auto-detection ready",
        null
      );
      return;
    }

    setRepoLinks(repoInfo.owner, repoInfo.repo);
    var releasesUrl = "https://github.com/" + repoInfo.owner + "/" + repoInfo.repo + "/releases";
    var latestEndpoint = "https://api.github.com/repos/" + repoInfo.owner + "/" + repoInfo.repo + "/releases/latest";
    var listEndpoint = "https://api.github.com/repos/" + repoInfo.owner + "/" + repoInfo.repo + "/releases?per_page=10";

    fetch(latestEndpoint, { headers: { Accept: "application/vnd.github+json" } })
      .then(function (res) {
        if (res.ok) return res.json().then(function (rel) { return [rel]; });
        return fetch(listEndpoint, { headers: { Accept: "application/vnd.github+json" } })
          .then(function (listRes) { return listRes.ok ? listRes.json() : []; });
      })
      .then(function (releases) {
        var matched = findReleaseWithApk(releases);
        if (matched) {
          applyReleaseData(matched.release, matched.apk, releasesUrl);
          return;
        }
        return fetch(listEndpoint, { headers: { Accept: "application/vnd.github+json" } })
          .then(function (listRes) { return listRes.ok ? listRes.json() : []; })
          .then(function (allReleases) {
            var fallbackMatch = findReleaseWithApk(allReleases);
            if (fallbackMatch) {
              applyReleaseData(fallbackMatch.release, fallbackMatch.apk, releasesUrl);
            } else {
              applyPendingState(
                "No .apk asset found in GitHub Releases yet.",
                "Publish your first APK release on GitHub",
                releasesUrl
              );
            }
          });
      })
      .catch(function () {
        applyPendingState(
          "Could not reach GitHub API — open Releases directly to download.",
          "GitHub Releases",
          releasesUrl
        );
      });
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", loadLatestRelease);
  } else {
    loadLatestRelease();
  }
})();

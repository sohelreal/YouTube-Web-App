const { ipcRenderer } = require('electron');

let adBlockActive = true;

ipcRenderer.on('toggle-adblock', (_event, enabled) => {
  adBlockActive = enabled;
});

const AD_HIDE_CSS = `
  ytd-ad-slot-renderer,
  ytd-in-feed-ad-layout-renderer,
  ytd-promoted-sparkles-web-renderer,
  ytd-promoted-video-renderer,
  ytd-display-ad-renderer,
  ytd-companion-slot-renderer,
  ytd-action-companion-ad-renderer,
  ytd-banner-promo-renderer,
  ytd-statement-banner-renderer,
  ytd-video-masthead-ad-v3-renderer,
  ytd-primetime-promo-renderer,
  #masthead-ad,
  #player-ads,
  .ytp-ad-overlay-container,
  .ytp-ad-message-container,
  .ytd-merch-shelf-renderer,
  ytd-enforcement-message-view-model {
    display: none !important;
  }
`;

function injectStyles() {
  if (document.getElementById('cleantube-adblock-css')) return;
  const style = document.createElement('style');
  style.id = 'cleantube-adblock-css';
  style.textContent = AD_HIDE_CSS;
  (document.head || document.documentElement).appendChild(style);
}

function handleVideoAds() {
  if (!adBlockActive) return;

  const player = document.querySelector('#movie_player');
  const video = document.querySelector('video.html5-main-video');

  // Skip or fast-forward any ad currently playing
  if (
    player &&
    (player.classList.contains('ad-showing') ||
      player.classList.contains('ad-interrupting'))
  ) {
    if (video) {
      video.muted = true;
      if (isFinite(video.duration) && video.duration > 0) {
        video.currentTime = video.duration;
      } else {
        video.playbackRate = 16;
      }
    }

    const skipSelectors = [
      '.ytp-skip-ad-button',
      '.ytp-ad-skip-button',
      '.ytp-ad-skip-button-modern',
      'button[id^="skip-button"]'
    ];

    for (const selector of skipSelectors) {
      const btn = document.querySelector(selector);
      if (btn) {
        btn.click();
      }
    }
  }

  // Dismiss anti-adblock popup if it appears
  const enforcement = document.querySelector('ytd-enforcement-message-view-model');
  if (enforcement) {
    const dialog = enforcement.closest('tp-yt-paper-dialog');
    if (dialog) {
      dialog.remove();
    }
    const backdrop = document.querySelector('tp-yt-iron-overlay-backdrop');
    if (backdrop) {
      backdrop.remove();
    }
    if (video && video.paused) {
      video.play().catch(() => {});
    }
  }
}

window.addEventListener('DOMContentLoaded', () => {
  injectStyles();

  const observer = new MutationObserver(() => {
    handleVideoAds();
  });

  observer.observe(document.documentElement, {
    childList: true,
    subtree: true
  });

  setInterval(handleVideoAds, 400);
});

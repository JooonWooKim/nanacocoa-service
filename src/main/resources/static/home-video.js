const video = document.querySelector("video");

video.play().catch(() => {
  video.controls = true;
  video.addEventListener("playing", () => {
    video.controls = false;
  }, { once: true });
});

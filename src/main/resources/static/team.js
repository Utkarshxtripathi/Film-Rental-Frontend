document.querySelectorAll(".portrait img").forEach((image) => {
  image.addEventListener("load", () => image.classList.add("is-loaded"));
  image.addEventListener("error", () => image.remove());
  if (image.complete && image.naturalWidth > 0) image.classList.add("is-loaded");
});

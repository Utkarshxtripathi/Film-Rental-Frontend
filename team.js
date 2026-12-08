const apiBaseUrl = (document.querySelector('meta[name="api-base-url"]')?.content || "http://localhost:8080")
  .trim()
  .replace(/\/+$/, "");

document.querySelectorAll("[data-workspace]").forEach((link) => {
  const memberKey = link.dataset.workspace;
  link.href = `${apiBaseUrl}/workspace/${encodeURIComponent(memberKey)}/data.json`;
});

document.querySelectorAll(".portrait img").forEach((image) => {
  image.addEventListener("load", () => image.classList.add("is-loaded"));
  image.addEventListener("error", () => image.remove());
  if (image.complete && image.naturalWidth > 0) image.classList.add("is-loaded");
});


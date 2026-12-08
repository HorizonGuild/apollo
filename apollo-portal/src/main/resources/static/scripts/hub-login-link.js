(function () {
  fetch("auth/hub/available", { credentials: "same-origin", redirect: "error" }).then(function (response) {
    if (response.status === 204) {
      document.getElementById("hub-login-link").hidden = false;
    }
  }).catch(function () {});
}());

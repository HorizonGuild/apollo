(function () {
  const ticket = window.location.hash.slice(1);
  window.history.replaceState(null, "", window.location.pathname);
  if (!/^[A-Za-z0-9_-]{40,96}$/.test(ticket)) {
    document.getElementById("status").textContent = "Apollo Portal sign-in could not be completed.";
    return;
  }
  const form = document.createElement("form");
  form.method = "POST";
  form.action = window.location.pathname;
  const field = document.createElement("input");
  field.type = "hidden";
  field.name = "ticket";
  field.value = ticket;
  form.appendChild(field);
  document.body.appendChild(form);
  form.submit();
}());

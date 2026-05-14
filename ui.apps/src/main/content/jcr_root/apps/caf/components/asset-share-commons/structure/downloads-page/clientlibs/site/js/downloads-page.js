async function cafToggleArtifacts(e){

  const _list = $(this).parent().find('.downloads-artifacts-list');
  $(_list).toggle();

  if ($(_list).is(":hidden")) {
    $(this).parent().find('.accordion-icon--plus').show();
    $(this).parent().find('.accordion-icon--minus').hide();
  }
  else {
    $(this).parent().find('.accordion-icon--plus').hide();
    $(this).parent().find('.accordion-icon--minus').show();
  }
}

$(document).ready(function() {
  /** REGISTER EVENTS **/
  $((function registerEvents() {

    $('body').on('click', '.downloads-artifacts-toggle', cafToggleArtifacts);

  }()));

  function showListToggles() {
    $('.downloads-artifacts-toggle').each(function() {
      if ($(this).parent().has('.downloads-artifacts-list').length > 0) {
        $(this).find('.accordion-icon').show();
      }
    });
  }

  showListToggles();
});
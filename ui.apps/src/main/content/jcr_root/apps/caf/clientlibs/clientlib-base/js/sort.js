$(document).ready(function() {
  let urlParams = new URLSearchParams(window.location.search);
  let currentSortColumn = urlParams.get('sortOrder') || 'startTime'; // Default column
  let currentSortDirection = urlParams.get('sortDirection') || 'desc'; // Default direction

  function updateSortIcons() {
    $('.sortable').each(function() {
      let column = $(this).data('sort');
      let icon = $(this).find('.sort-icon');
      icon.text('');

      if (column === currentSortColumn) {
        icon.text(currentSortDirection === 'asc' ? ' ▲' : ' ▼');
      }
    });
  }

  $('.sortable').click(function() {
    let column = $(this).data('sort');
    let direction = (column === currentSortColumn && currentSortDirection === 'asc') ? 'desc' : 'asc';

    let url = new URL(window.location.href);
    url.searchParams.set('sortOrder', column);
    url.searchParams.set('sortDirection', direction);
    window.location.href = url.toString();
  });

  updateSortIcons();
});

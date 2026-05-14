function initializeTableSorting(table) {
    if (!table) return;

    const headers = table.querySelectorAll("th");
    let lastSortedHeader = null;
    let lastSortAsc = true;

    headers.forEach(th => {
        // Add visual indicator setup
        th.style.cursor = "pointer";
        th.addEventListener("click", () => {
            const tbody = table.querySelector("tbody");
            if (!tbody) return;
            const rows = Array.from(tbody.querySelectorAll("tr.accordion-row"));

            // --- Determine sort direction ---
            let isAsc = true;
            if (th === lastSortedHeader) {
                isAsc = !lastSortAsc;
            }
            lastSortedHeader = th;
            lastSortAsc = isAsc;

            // --- Reset all headers first ---
            headers.forEach(h => h.classList.remove("sorted-asc", "sorted-desc"));
            th.classList.add(isAsc ? "sorted-asc" : "sorted-desc");

            // --- Get column index ---
            const colIndex = Array.from(th.parentNode.children).indexOf(th);

            // --- Sort logic ---
            rows.sort((a, b) => {
                const aText = (a.children[colIndex]?.innerText || "").trim().toLowerCase();
                const bText = (b.children[colIndex]?.innerText || "").trim().toLowerCase();

                // Date detection
                const aDate = Date.parse(aText);
                const bDate = Date.parse(bText);
                if (!isNaN(aDate) && !isNaN(bDate)) {
                    return isAsc ? aDate - bDate : bDate - aDate;
                }

                // Numeric detection
                const aNum = parseFloat(aText.replace(/[^\d.-]/g, ""));
                const bNum = parseFloat(bText.replace(/[^\d.-]/g, ""));
                if (!isNaN(aNum) && !isNaN(bNum)) {
                    return isAsc ? aNum - bNum : bNum - aNum;
                }

                // Default string sort
                return isAsc ? aText.localeCompare(bText) : bText.localeCompare(aText);
            });

            // --- Rebuild tbody with accordion detail pairs preserved ---
            tbody.innerHTML = "";
            rows.forEach(row => {
                const details = row.nextElementSibling?.classList.contains("accordion-details")
                    ? row.nextElementSibling
                    : null;
                tbody.appendChild(row);
                if (details) tbody.appendChild(details);
            });
        });
    });
}

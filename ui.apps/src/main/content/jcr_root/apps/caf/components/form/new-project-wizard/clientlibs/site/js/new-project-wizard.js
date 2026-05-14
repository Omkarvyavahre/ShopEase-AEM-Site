$(document).ready(function () {
    "use strict";

    const wizard = document.querySelector('[data-component="new-project-wizard"]');
    if (!wizard) return;

    const form = wizard.querySelector("form");
    const steps = wizard.querySelectorAll(".wizard-step:not(.submissions-page)");
    const submissionsSection = wizard.querySelector(".submissions-page");
    const prevBtn = wizard.querySelector(".wizard-prev");
    const nextBtn = wizard.querySelector(".wizard-next");
    const submitBtn = wizard.querySelector(".wizard-submit");
    const breadcrumbItems = document.querySelectorAll(".caf-breadcrumb span");
    const sidebarItems = document.querySelectorAll(".caf-sidebar nav li");
    let currentStep = 0;

    // === Prevent Flicker on Load ===
    wizard.style.visibility = "hidden";
    steps.forEach(step => {
        step.style.display = "none";
        step.classList.remove("active");
    });

    // === Sidebar Active State ===
    sidebarItems.forEach((item, i) => {
        item.addEventListener("click", async () => {
            const tabText = item.textContent.trim();

            sidebarItems.forEach(li => li.classList.remove("active"));
            item.classList.add("active");

            // --- Handle "Submissions for Licensor" tab separately ---
            if (tabText === "Submissions for Licensor") {
                steps.forEach(step => step.style.display = "none");
                submissionsSection.style.display = "block";
                submissionsSection.classList.add("active");
                // Optionally trigger your fetch() call here
                return;
            }

            // --- Default: show wizard steps ---
            submissionsSection.style.display = "none";
            submissionsSection.classList.remove("active");

            if (validateStep(currentStep)) showStep(i);
        });
    });

    // === Step Control ===
    function showStep(index) {
        steps.forEach((step, i) => {
            if (i === index) {
                step.style.display = "block";
                step.classList.add("active");
            } else {
                step.style.display = "none";
                step.classList.remove("active");
            }
        });

        if (prevBtn) prevBtn.disabled = index === 0;
        if (nextBtn) nextBtn.style.display = (index === steps.length - 1) ? "none" : "inline-block";
        if (submitBtn) submitBtn.classList.toggle("hidden", index !== steps.length - 1);

        breadcrumbItems.forEach((crumb, i) => crumb.classList.toggle("active", i === index));
        currentStep = index;
    }

    // === Currency Validation ===
    function validateCurrency(value) {
        if (!value) return true;
        const currencyRegex = /^\$?\d{1,3}(,\d{3})*(\.\d{1,2})?$/;
        return currencyRegex.test(value.trim());
    }

    // === Phone Number Validation ===
    function validatePhoneNumber(value) {
        if (!value) return true;
        const trimmed = value.trim();
        const phoneRegex = /^(\+?\d{1,3}[\s\-]?)?(\(?\d{3}\)?[\s\-]?)?\d{3}[\s\-]?\d{4}$/;
        return phoneRegex.test(trimmed);
    }

    // === Step Validation ===
    function validateStep(stepIndex) {
        const step = document.querySelectorAll(".wizard-step")[stepIndex];
        let valid = true;

        step.querySelectorAll("[required]").forEach(field => {
            let isEmpty = false;
            if (field.type === "checkbox") {
                isEmpty = !field.checked;
            } else {
                isEmpty = !field.value || field.value.trim() === "";
            }

            if (isEmpty && !field.readOnly) {
                field.classList.add("invalid");
                valid = false;
            } else {
                field.classList.remove("invalid");
            }
        });

        // Currency and phone validations
        const wholesale = document.getElementById("estimatedWholesalePrice");
        const retail = document.getElementById("estimatedRetailPrice");
        [wholesale, retail].forEach(field => {
            if (field && field.value && !validateCurrency(field.value)) {
                field.classList.add("invalid");
                valid = false;
            } else if (field) field.classList.remove("invalid");
        });

        const workNumber = document.getElementById("workNumber");
        if (workNumber && !workNumber.readOnly) {
            const value = workNumber.value.trim();
            if (value && !validatePhoneNumber(value)) {
                workNumber.classList.add("invalid");
                valid = false;
            } else workNumber.classList.remove("invalid");
        }

        return valid;
    }

    // === Navigation ===
    if (prevBtn) prevBtn.addEventListener("click", () => {
        if (currentStep > 0) showStep(currentStep - 1);
    });

    if (nextBtn) nextBtn.addEventListener("click", () => {
        if (validateStep(currentStep) && currentStep < steps.length - 1) showStep(currentStep + 1);
    });

    sidebarItems.forEach((item, i) => {
        item.addEventListener("click", () => {
            if (validateStep(currentStep)) showStep(i);
        });
    });

    // === Contract / Property Logic ===
    const contractSelect = document.getElementById("contractNumber");
    const propertySelect = document.getElementById("property");
    const primaryPropertySelect = document.getElementById("primaryProperty");
    const startField = document.getElementById("contractStart");
    const endField = document.getElementById("contractEnd");
    const dealMaker = document.getElementById("dealMaker");
    const leadReviewer = document.getElementById("leadReviewer");
    const statusField = document.getElementById("contractStatus");

    const productTypeEl = document.getElementById("productType");
    const territoryEl = document.getElementById("territories");
    const channelsEl = document.getElementById("distributionChannels");
    const contractsMatrixEl = document.getElementById("contractsMatrixJson");

    [primaryPropertySelect, productTypeEl, contractSelect, territoryEl, channelsEl].forEach(el => {
        if (el) el.disabled = true;
    });

    if (contractsMatrixEl) {
        let contractsMatrix = [];
        try {
            contractsMatrix = JSON.parse(contractsMatrixEl.textContent.trim());
        } catch (e) {
            console.error("Failed to parse contractsMatrixJson", e);
        }

        // ---- Helper functions ----
        function uniqueByIdAndName(items) {
            const map = new Map();
            for (const item of items) {
                if (!item || !item.id) continue;
                map.set(item.id, item.name || item.id);
            }
            return Array.from(map, ([id, name]) => ({ id, name }));
        }

        function populateDropdown(selectEl, items, includeSelectOption = false) {
            if (!selectEl) return;
            const selectedValue = selectEl.value;
            selectEl.innerHTML = "";
            const frag = document.createDocumentFragment();

            if (includeSelectOption) {
                const defaultOpt = document.createElement("option");
                defaultOpt.value = "";
                defaultOpt.textContent = "-Select-";
                frag.appendChild(defaultOpt);
            }

            items.forEach(({ id, name }) => {
                const opt = document.createElement("option");
                opt.value = id;
                opt.textContent = name;
                frag.appendChild(opt);
            });

            selectEl.appendChild(frag);
            if (selectedValue && items.some(i => i.id === selectedValue)) {
                selectEl.value = selectedValue;
            }
        }

        function getContractsFiltered(filters) {
            const { props, productType, territories, channels } = filters;
            return contractsMatrix.filter(c => {
                const propsMatch = props.length === 0 || props.every(pid => c.properties.some(p => p.id === pid));
                const productMatch = !productType || c.productType.id === productType;
                const territoryMatch = territories.length === 0 || territories.every(tid => c.territories.some(t => t.id === tid));
                const channelMatch = channels.length === 0 || channels.every(cid => c.salesChannels.some(ch => ch.id === cid));
                return propsMatch && productMatch && territoryMatch && channelMatch;
            });
        }

        let debounceTimer;
        function debounce(func, delay) {
            clearTimeout(debounceTimer);
            debounceTimer = setTimeout(func, delay);
        }

        function refreshDropdownsFromSelections(triggeredBy = null) {
            debounce(() => {
                const selectedProps = Array.from(propertySelect.selectedOptions).map(o => o.value);
                const currentProductType = productTypeEl.value || null;
                const selectedTerritories = Array.from(territoryEl.selectedOptions).map(o => o.value);
                const selectedChannels = Array.from(channelsEl.selectedOptions).map(o => o.value);
                const currentContractValue = contractSelect.value;

                if (selectedProps.length === 0) {
                    [productTypeEl, contractSelect, territoryEl, channelsEl].forEach(el => {
                        el.disabled = true;
                        el.innerHTML = "";
                    });
                    contractSelect.readOnly = false;
                    return;
                }

                [productTypeEl, contractSelect, territoryEl, channelsEl].forEach(el => el.disabled = false);

                const previousContractCount = contractSelect.options.length - 1;

                const filteredContracts = getContractsFiltered({
                    props: selectedProps,
                    productType: currentProductType,
                    territories: selectedTerritories,
                    channels: selectedChannels
                });

                const grewLarger = filteredContracts.length > previousContractCount;

                // reset invalid contract
                const contractStillValid = filteredContracts.some(c => c.contractIndivNo === currentContractValue);
                if (!contractStillValid) {
                    contractSelect.value = "";
                    [startField, endField, dealMaker, statusField].forEach(f => { if (f) f.value = ""; });
                }

                const productTypeItems = uniqueByIdAndName(filteredContracts.map(c => c.productType));
                populateDropdown(productTypeEl, productTypeItems, true);

                const effectiveProductType = productTypeEl.value || null;
                const filteredContracts2 = getContractsFiltered({
                    props: selectedProps,
                    productType: effectiveProductType,
                    territories: selectedTerritories,
                    channels: selectedChannels
                });

                // --- Contract dropdown refresh ---
                if (grewLarger || triggeredBy === "properties" || !contractSelect.value) {
                    populateDropdown(
                        contractSelect,
                        filteredContracts2.map(c => ({ id: c.contractIndivNo, name: c.contractIndivNo })),
                        true
                    );

                    Array.from(contractSelect.options).forEach(opt => {
                        const c = filteredContracts2.find(fc => fc.contractIndivNo === opt.value);
                        if (c) {
                            opt.dataset.start = c.termStartDt || "";
                            opt.dataset.end = c.termEndDt || "";
                            opt.dataset.deal = c.dealMaker?.dealMakerName || "";
                            opt.dataset.status = c.status || "";
                        }
                    });
                }

                // auto-select single contract + toggle readonly
                if (filteredContracts2.length === 1) {
                    if (!contractSelect.value) {
                        contractSelect.value = filteredContracts2[0].contractIndivNo;
                        contractSelect.dispatchEvent(new Event("change"));
                    }
                    contractSelect.readOnly = true;
                } else {
                    contractSelect.readOnly = false;
                }

                // update dependent lists
                const territoryItems = uniqueByIdAndName(filteredContracts2.flatMap(c => c.territories));
                populateDropdown(territoryEl, territoryItems);

                const channelItems = uniqueByIdAndName(filteredContracts2.flatMap(c => c.salesChannels));
                populateDropdown(channelsEl, channelItems);
            }, 150);
        }

        // === Property change ===
        if (propertySelect) {
            propertySelect.addEventListener("change", () => {
                const selectedProps = Array.from(propertySelect.selectedOptions).map(o => ({
                    value: o.value,
                    label: o.textContent
                }));

                primaryPropertySelect.innerHTML = "";
                if (selectedProps.length > 0) {
                    selectedProps.forEach(prop => {
                        const opt = document.createElement("option");
                        opt.value = prop.value;
                        opt.textContent = prop.label;
                        primaryPropertySelect.appendChild(opt);
                    });

                    primaryPropertySelect.disabled = false;
                    primaryPropertySelect.required = true;

                    if (selectedProps.length === 1) {
                        primaryPropertySelect.value = selectedProps[0].value;
                    } else {
                        const defaultOpt = document.createElement("option");
                        defaultOpt.value = "";
                        defaultOpt.textContent = "-Select-";
                        primaryPropertySelect.insertBefore(defaultOpt, primaryPropertySelect.firstChild);
                        primaryPropertySelect.value = "";
                    }
                } else {
                    primaryPropertySelect.disabled = true;
                    primaryPropertySelect.required = false;
                }

                refreshDropdownsFromSelections("properties");
            });
        }

        // === Event bindings for other filters ===
        ["change"].forEach(eventType => {
            productTypeEl.addEventListener(eventType, refreshDropdownsFromSelections);
            territoryEl.addEventListener(eventType, refreshDropdownsFromSelections);
            channelsEl.addEventListener(eventType, refreshDropdownsFromSelections);
        });

        // === Contract selection ===
        contractSelect.addEventListener("change", () => {
            const selectedContractId = contractSelect.value;
            const selectedContract = contractsMatrix.find(c => c.contractIndivNo === selectedContractId);

            if (!selectedContractId) {
                refreshDropdownsFromSelections();
                [startField, endField, dealMaker, statusField].forEach(f => { if (f) f.value = ""; });
                if (leadReviewer) leadReviewer.value = "AUTO_ASSIGN";
                return;
            }

            if (!selectedContract) return;

            startField.value = selectedContract.termStartDt || "";
            endField.value = selectedContract.termEndDt || "";
            dealMaker.value = selectedContract.dealMaker?.dealMakerName || "";
            if (leadReviewer) leadReviewer.value = "AUTO_ASSIGN";
            statusField.value = selectedContract.status || "";

            populateDropdown(productTypeEl, [selectedContract.productType], true);
            productTypeEl.value = selectedContract.productType?.id || "";

            populateDropdown(territoryEl, selectedContract.territories || []);
            populateDropdown(channelsEl, selectedContract.salesChannels || []);
        });
    }

    // === Category Parents Display ===
    const categoryJsonEl = document.getElementById("categoryParentsJson");
    if (categoryJsonEl) {

        const categorySpan = document.querySelector(".category-parent");
        const formEl = document.querySelector("form");
        let hiddenCategoryInput = formEl ? formEl.querySelector("input[name='category']") : null;

        if (!hiddenCategoryInput && formEl) {
            hiddenCategoryInput = document.createElement("input");
            hiddenCategoryInput.type = "hidden";
            hiddenCategoryInput.name = "category";
            formEl.appendChild(hiddenCategoryInput);
        }

        let categoryParentsData = {};
        if (categoryJsonEl) {
            try {
                categoryParentsData = JSON.parse(categoryJsonEl.textContent.trim());
            } catch (e) {
                console.error("Failed to parse categoryParentsJson", e);
            }
        }

        function updateCategoryParentDisplay() {
            if (!productTypeEl || !categorySpan || !hiddenCategoryInput) return;

            const productTypeId = productTypeEl.value;
            if (!productTypeId || !categoryParentsData[productTypeId]) {
                categorySpan.textContent = "";
                hiddenCategoryInput.value = "";
                return;
            }

            const hierarchy = categoryParentsData[productTypeId];
            // Sort from root (level 0) to leaf (highest level)
            const sorted = hierarchy.sort((a, b) => parseInt(a.categoryLevel) - parseInt(b.categoryLevel));

            // --- Display top-two ---
            const topTwo = sorted
                .filter(c => c.categoryLevel >= 1 && c.categoryLevel <= 3)
                .slice(0, 2)
                .map(c => c.categoryName);

            categorySpan.textContent = topTwo.length > 0 ? topTwo.join(": ") : "";

            // --- Hidden input full ID chain ---
            const idChain = sorted.map(c => c.categoryId);

            // Append the Product Type ID (final leaf)
            if (!idChain.includes(productTypeId)) {
                idChain.push(productTypeId);
            }

            hiddenCategoryInput.value = categorySpan.textContent; //JSON.stringify(idChain);
        }

        // Bind updates to Product Type change
        if (productTypeEl) {
            productTypeEl.addEventListener("change", updateCategoryParentDisplay);
        }

        // Also refresh when contracts or product types are auto-selected
        document.addEventListener("contractsRefreshed", updateCategoryParentDisplay);
    }

    // === File Upload to AEM (before Fusion submission) ===
    async function uploadFiles(files, uuid) {
        const uploaded = [];
        for (const file of files) {
            const fd = new FormData();
            fd.append("file", file);
            try {
                const resp = await fetch("/conf/caf/services/workfront/fusion/new-project-wizard-file-submit?aem_id=" + uuid, { method: "POST", body: fd });
                if (resp.ok) {
                    const json = await resp.json();
                    if (json.url) uploaded.push(json.url);
                } else console.error("Upload failed for", file.name);
            } catch (err) {
                console.error("Upload error for", file.name, err);
            }
        }
        return uploaded;
    }

    // === Submit as JSON ===
    if (form) {
        form.addEventListener("submit", async (e) => {
            e.preventDefault();
            if (!validateStep(currentStep)) return;

            const uuid = uuidv4();
            const hiddenInput = document.createElement('input');
            hiddenInput.type = 'hidden';
            hiddenInput.name = 'aem_id';
            hiddenInput.value = uuid;
            form.appendChild(hiddenInput);

            const formData = new FormData(form);
            const data = {};
            formData.forEach((value, key) => {
                if (data[key]) {
                    if (!Array.isArray(data[key])) data[key] = [data[key]];
                    data[key].push(value);
                } else data[key] = value;
            });

            const attachmentInput = document.getElementById("attachmentUpload");
            let uploadedFiles = [];
            if (attachmentInput && attachmentInput.files.length > 0) {
                uploadedFiles = await uploadFiles(attachmentInput.files, uuid);
            }
            data["uploaded_files"] = uploadedFiles;

            let messageBox = document.querySelector(".wizard-message");
            if (!messageBox) {
                messageBox = document.createElement("div");
                messageBox.className = "wizard-message";
                form.prepend(messageBox);
            }
            messageBox.textContent = "Submitting...";
            messageBox.className = "wizard-message submitting";

            try {
                const response = await fetch("/conf/caf/services/workfront/fusion/new-project-wizard-submit", {
                    method: "POST",
                    headers: { "Content-Type": "application/json" },
                    body: JSON.stringify(data)
                });

                if (response.ok) {
                    messageBox.textContent = "Your request has been submitted.";
                    messageBox.className = "wizard-message success";

                    [prevBtn, nextBtn, submitBtn].forEach(btn => { if (btn) btn.style.display = "none"; });

                    const restartBtn = document.createElement("button");
                    restartBtn.type = "button";
                    restartBtn.textContent = "Start Another Project";
                    restartBtn.className = "wizard-restart";
                    restartBtn.style.marginTop = "1rem";

                    restartBtn.addEventListener("click", () => {
                        messageBox.remove();
                        restartBtn.remove();
                        form.reset();
                        form.querySelectorAll("select, input, textarea").forEach(el => {
                            el.disabled = false;
                            el.classList.remove("invalid");
                        });
                        if (prevBtn) { prevBtn.style.display = "inline-block"; prevBtn.disabled = true; }
                        if (submitBtn) { submitBtn.classList.add("hidden"); submitBtn.style.display = "inline-block"; }
                        if (nextBtn) nextBtn.style.display = "inline-block";
                        showStep(0);
                    });

                    form.querySelector(".wizard-navigation").appendChild(restartBtn);
                } else {
                    messageBox.textContent = "Submission failed. Please try again.";
                    messageBox.className = "wizard-message error";
                }
            } catch (err) {
                console.error("Submission error", err);
                messageBox.textContent = "An unexpected error occurred.";
                messageBox.className = "wizard-message error";
            }
        });
    }

    // === Initialize ===
    showStep(0);
    wizard.style.visibility = "visible";
    wizard.classList.add("ready");








    // === Submissions for Licensor (Improved with Accordion + UI Toggles) ===
    const submissionsTab = Array.from(sidebarItems).find(li => li.textContent.trim() === "Submissions for Licensor");

    if (submissionsTab && submissionsSection) {
        submissionsTab.addEventListener("click", async () => {
            sidebarItems.forEach(li => li.classList.remove("active"));
            submissionsTab.classList.add("active");

            hideCommentsSection();

            // Hide wizard UI
            showWizardPage(submissionsSection);

            submissionsSection.classList.add("active");

            // Hide breadcrumb and nav buttons
            const form = document.querySelector(".cmp-form");
            if (form) form.style.display = "none";
            const breadcrumbBar = document.querySelector(".caf-breadcrumb");
            const wizardNav = document.querySelector(".wizard-navigation");
            if (breadcrumbBar) breadcrumbBar.style.display = "none";
            if (wizardNav) wizardNav.style.display = "none";

            const table = submissionsSection.querySelector(".submissions-table");
            const tbody = table.querySelector("tbody");
            const loading = submissionsSection.querySelector(".loading-text");

            loading.classList.remove("hidden");
            table.classList.add("hidden");

            try {
                const response = await fetch("/conf/caf/services/workfront/get-licensee-submissions");
                if (!response.ok) throw new Error("Failed to fetch submissions");

                const json = await response.json();
                const projects = json.data || [];

                tbody.innerHTML = "";

                if (projects.length > 0) {
                    projects.forEach((p, index) => {
                        const pv = p.parameterValues || {};
                        const get = key => (pv[key] !== undefined ? pv[key] : "—");

                        const statusMap = {
                            "CUR": "Current",
                            "APR": "Approved",
                            "PLN": "Planned",
                            "CMP": "Completed",
                            "ONH": "On Hold",
                            "CAN": "Cancelled"
                        };
                        const statusLabel = statusMap[p.status] || p.status || "Unknown";

                        // --- Main Row (accordion trigger) ---
                        const tr = document.createElement("tr");
                        tr.classList.add("accordion-row");






                        // --- Parse uploaded file URLs from Workfront (absolute URLs) ---
                        const fileString = pv["DE:aem_file_paths"] || "";
                        const uploadedFiles = fileString
                            ? fileString.split(",").map(f => f.trim()).filter(f => f.length > 0)
                            : [];

                        const thumbHTML =
                            uploadedFiles.length > 0
                                ? `<div class="thumbnail-strip">
        ${uploadedFiles
                                    .slice(0, 3)
                                    .map((url, i) => {
                                        // Extract the repository path starting at /content/dam
                                        const match = url.match(/(\/content\/dam\/[^\s]+)/);
                                        const repoPath = match ? match[1].replace(/\/$/, "") : null;

                                        if (!repoPath) return "";

                                        const thumbnailUrl = `${repoPath}/_jcr_content/renditions/cq5dam.thumbnail.319.319.png`;

                                        return `
              <div class="thumbnail" data-asset-path="${repoPath}" title="Click to preview">
                <img src="${thumbnailUrl}"
                     alt="Thumbnail ${i + 1}" loading="lazy"/>
              </div>`;
                                    })
                                    .join("")}
        ${
                                    uploadedFiles.length > 3
                                        ? `<span class="more-count">+${uploadedFiles.length - 3}</span>`
                                        : ""
                                }
      </div>`
                                : "";




                        const submittedDate = normalizeDateString(p.entryDate);

                        tr.innerHTML = `
  <td class="proj-name">
    <span class="accordion-icon">▶</span>
    <div class="proj-header">
      <strong>${p.name || "Untitled Project"}</strong>
      <!--<small>Company: ${get("DE:company_name")}</small>-->
    </div>
  </td>
  <td class="proj-thumbnails">
    ${thumbHTML || ""}
  </td>
  <td class="proj-status">
    <span class="status-badge status-${statusLabel.toLowerCase().replace(/\s+/g, "-")}">
      ${statusLabel}
    </span>
  </td>
  <td>${submittedDate
        ? submittedDate.toISOString().slice(0, 10)
        : "—"}</td>
  <td>${get("DE:contract_number")}</td>
  <td>${get("DE:approval_stage")}</td>
  <td>${get("DE:property_label")}</td>
  <td>${get("DE:product_type_label")}</td>
  <td>${get("DE:estimated_ship_date")}</td>
`;








                        // --- Accordion details row ---
                        const detailsTr = document.createElement("tr");
                        detailsTr.classList.add("accordion-details");
                        detailsTr.style.display = "none";

                        const detailsTable = document.createElement("table");
                        detailsTable.classList.add("inner-details-table");

                        // Pretty fieldname formatter
                        const formatFieldName = key => {
                            return key
                                .replace(/^DE:/, "")             // remove "DE:"
                                .replace(/_/g, " ")              // underscores to spaces
                                .split(" ")                      // capitalize words
                                .map(w => w.charAt(0).toUpperCase() + w.slice(1))
                                .join(" ");
                        };

                        const detailRows = Object.entries(pv)
                            .map(([k, v]) => `<tr><td>${formatFieldName(k)}</td><td>${v}</td></tr>`)
                            .join("");

                        detailsTable.innerHTML = `
        <thead><tr><th>Field</th><th>Value</th></tr></thead>
        <tbody>${detailRows}</tbody>
    `;


                        // Call this after populating tbody in new-project-wizard.js
                        initializeTableSorting(document.getElementById("submissionsTable"));


                        const detailsTd = document.createElement("td");
                        detailsTd.colSpan = 8;
                        detailsTd.appendChild(detailsTable);
                        detailsTr.appendChild(detailsTd);

                        // --- Toggle accordion behavior (ignore thumbnails and inner clicks) ---
                        tr.addEventListener("click", (e) => {
                            // if click came from a thumbnail or inside the thumbnail strip, ignore it
                            if (e.target.closest(".thumbnail") || e.target.closest(".thumbnail-strip")) {
                                return;
                            }

                            const expanded = detailsTr.style.display === "table-row";

                            document.querySelectorAll(".accordion-details").forEach(row => {
                                row.style.display = "none";
                                const icon = row.previousElementSibling?.querySelector(".accordion-icon");
                                if (icon) icon.textContent = "▶";
                            });

                            if (!expanded) {
                                detailsTr.style.display = "table-row";
                                tr.querySelector(".accordion-icon").textContent = "▼";
                            }
                        });


                        tbody.appendChild(tr);
                        tbody.appendChild(detailsTr);
                    });

                    // === Enable sorting for comments table ===
                    initializeTableSorting(table);

                    loading.classList.add("hidden");
                    table.classList.remove("hidden");
                } else {
                    loading.textContent = "You currently have no submissions for review.";
                    loading.classList.remove("hidden");
                    table.classList.add("hidden");
                }
            } catch (err) {
                console.error(err);
                loading.textContent = "Error loading submissions.";
            }
        });
    }











    // === Comments for Licensee Tab (updated for static HTML structure) ===
    const commentsTab = Array.from(sidebarItems).find(li => li.textContent.trim() === "Comments for Licensee");
    const commentsSection = document.querySelector(".comments-page");

    if (commentsTab && commentsSection) {
        commentsTab.addEventListener("click", async () => {
            // Sidebar state
            sidebarItems.forEach(li => li.classList.remove("active"));
            commentsTab.classList.add("active");

            // Hide everything else
            showWizardPage(commentsSection);

            submissionsSection.classList.remove("active");

            // Hide breadcrumb/nav + form
            const form = document.querySelector(".cmp-form");
            const breadcrumbBar = document.querySelector(".caf-breadcrumb");
            const wizardNav = document.querySelector(".wizard-navigation");
            if (form) form.style.display = "none";
            if (breadcrumbBar) breadcrumbBar.style.display = "none";
            if (wizardNav) wizardNav.style.display = "none";

            // Show Comments section
            commentsSection.classList.add("active");

            const loading = commentsSection.querySelector(".loading-text");
            const table = commentsSection.querySelector(".comments-table");
            const tbody = table.querySelector("tbody");

            loading.textContent = "Loading comments...";
            loading.classList.remove("hidden");
            table.classList.add("hidden");
            tbody.innerHTML = "";

            try {
                const response = await fetch("/conf/caf/services/workfront/get-licensee-comments");
                if (!response.ok) throw new Error("Failed to fetch comments");

                const json = await response.json();
                const projects = json.data || [];

                const decodeUnicode = str => {
                    if (!str) return "";
                    try { return JSON.parse('"' + str.replace(/"/g, '\\"') + '"'); }
                    catch { return str; }
                };

                if (projects.length > 0) {
                    projects.forEach(proj => {
                        const updates = proj.updates || [];
                        updates.forEach(update => {
                            const message = decodeUnicode(update.message).replace(/\n/g, "<br/>");
                            const submittedDate = normalizeDateString(update.entryDate);
                            const tr = document.createElement("tr");
                            tr.classList.add("accordion-row");
                            tr.innerHTML = `
              <td>${proj.name || "Untitled Project"}</td>
              <td>${update.enteredByName || "—"}</td>
              <td class="comment-preview">${message.slice(0, 100)}</td>
              <td>${submittedDate ? submittedDate.toISOString().slice(0,10) : "—"}</td>
              <td>${update.refObjCode === "DOCU" ? "File" : "Request"}</td>
            `;

                            const detailsTr = document.createElement("tr");
                            detailsTr.classList.add("accordion-details");
                            detailsTr.style.display = "none";
                            detailsTr.innerHTML = `
              <td colspan="5">
                <div class="comment-full"><p>${message}</p></div>
              </td>`;

                            tr.addEventListener("click", () => {
                                const expanded = detailsTr.style.display === "table-row";
                                document.querySelectorAll(".accordion-details").forEach(r => (r.style.display = "none"));
                                if (!expanded) detailsTr.style.display = "table-row";
                            });

                            tbody.appendChild(tr);
                            tbody.appendChild(detailsTr);
                        });
                    });

                    loading.classList.add("hidden");
                    table.classList.remove("hidden");

                } else {
                    loading.textContent = "No comments available.";
                    loading.classList.remove("hidden");
                }
            } catch (err) {
                console.error(err);
                loading.textContent = "Error loading comments.";
            }
        });
    }




    // === Unified Tab Visibility Control ===
    function showWizardPage(sectionToShow) {
        // Hide all wizard-step pages (including comments/submissions)
        document.querySelectorAll(".wizard-step").forEach(sec => {
            sec.style.display = "none";
            sec.classList.remove("active");
        });

        // Hide breadcrumb/nav + form
        const form = document.querySelector(".cmp-form");
        const breadcrumbBar = document.querySelector(".caf-breadcrumb");
        const wizardNav = document.querySelector(".wizard-navigation");
        if (form) form.style.display = "none";
        if (breadcrumbBar) breadcrumbBar.style.display = "none";
        if (wizardNav) wizardNav.style.display = "none";

        // Show the requested section
        if (sectionToShow) {
            sectionToShow.style.display = "block";
            sectionToShow.classList.add("active");
        }
    }











// === Restore wizard UI when back on New Projects ===
    const newProjectsTab = Array.from(sidebarItems).find(li => li.textContent.trim() === "New Projects");
    if (newProjectsTab) {
        newProjectsTab.addEventListener("click", () => {
            submissionsSection.style.display = "none";
            submissionsSection.classList.remove("active");

            const form = document.querySelector(".cmp-form");
            if (form) form.style.display = "";
            const breadcrumbBar = document.querySelector(".caf-breadcrumb");
            const wizardNav = document.querySelector(".wizard-navigation");
            if (breadcrumbBar) breadcrumbBar.style.display = "";
            if (wizardNav) wizardNav.style.display = "";

            showStep(0);
        });
    }

    function uuidv4() {
        return "10000000-1000-4000-8000-100000000000".replace(/[018]/g, c =>
            (+c ^ crypto.getRandomValues(new Uint8Array(1))[0] & 15 >> +c / 4).toString(16)
        );
    }





    async function fetchAssetMetadata(assetPath) {
        try {
            const response = await fetch(assetPath + "/_jcr_content/metadata.2.json");
            if (!response.ok) throw new Error("Failed to fetch metadata.2.json");
            return await response.json();
        } catch (err) {
            console.warn("Metadata.2 fetch failed for", assetPath, err);
            return null;
        }
    }


    function buildAssetViewer(assetPath, mimeType) {
        const viewer = document.createElement("div");
        viewer.classList.add("caf-asset-viewer-wrapper");

        if (mimeType.startsWith("image/")) {
            viewer.innerHTML = `<img src="${assetPath}" alt="Preview" />`;
        } else if (mimeType.startsWith("video/")) {
            viewer.innerHTML = `
      <video controls preload="metadata">
        <source src="${assetPath}" type="${mimeType}">
        Your browser does not support the video tag.
      </video>`;
        } else if (mimeType === "application/pdf") {
            viewer.innerHTML = `
      <iframe src="${assetPath}" title="PDF Preview"></iframe>`;
        } else {
            viewer.innerHTML = `
      <div class="caf-generic-preview">
        <p>No inline preview available.</p>
        <a href="${assetPath}" target="_blank">Download Asset</a>
      </div>`;
        }

        return viewer;
    }

    document.querySelector(".submissions-page").addEventListener("click", async (e) => {
        const thumb = e.target.closest(".thumbnail");
        if (!thumb) return;

        e.stopPropagation();
        e.preventDefault();

        const assetPath = thumb.dataset.assetPath;
        const modal = document.getElementById("caf-asset-modal");
        const titleEl = document.getElementById("caf-asset-title");
        const metaType = document.getElementById("caf-asset-type");
        const metaSize = document.getElementById("caf-asset-size");
        const metaRes = document.getElementById("caf-asset-resolution");
        const metaCreated = document.getElementById("caf-asset-created");
        const metaModified = document.getElementById("caf-asset-modified");
        const viewerContainer = document.getElementById("caf-asset-viewer");
        const tagsContainer = document.getElementById("caf-asset-tags");
        tagsContainer.innerHTML = ""; // clear old tags

        // Reset previous viewer content
        viewerContainer.innerHTML = "<div class='loading'>Loading...</div>";

        // Set title
        titleEl.textContent = decodeURIComponent(assetPath.split("/").pop());

        // Fetch metadata from AEM
        const metadata = await fetchAssetMetadata(assetPath);

        let mimeType = "application/octet-stream";

        if (metadata) {
            mimeType = metadata["dc:format"] || mimeType;
            metaType.textContent = mimeType.toUpperCase();
            metaSize.textContent = metadata["dam:size"]
                ? (metadata["dam:size"] / 1024 / 1024).toFixed(2) + " MB"
                : "—";
            metaRes.textContent =
                metadata["tiff:ImageWidth"] && metadata["tiff:ImageLength"]
                    ? `${metadata["tiff:ImageWidth"]} × ${metadata["tiff:ImageLength"]}`
                    : "—";
            metaCreated.textContent = metadata["jcr:lastModified"]?.substring(0, 10) || "—";
            metaModified.textContent = metadata["jcr:lastModified"]?.substring(0, 10) || "—";

            if (metadata["dam:colorDistribution"]) {
                const colors = Object.values(metadata["dam:colorDistribution"])
                    .filter(c => c.name && Array.isArray(c.rgb));

                if (colors.length > 0) {
                    tagsContainer.innerHTML = `
                      <div class="meta-row"><strong>Colors:</strong></div>
                      <div class="color-list">
                        ${colors
                        .map(c => {
                            const [r, g, b] = c.rgb;
                            const tooltip = `${c.name} (${Math.round(c.coverage * 100)}%)`;
                            return `
                              <span class="color-chip" 
                                    style="background-color: rgb(${r}, ${g}, ${b});" 
                                    title="${tooltip}">
                                ${c.name}
                              </span>`;
                        })
                        .join("")}
                      </div>`;
                } else {
                    tagsContainer.innerHTML = `<div class="meta-row"><strong>Colors:</strong> <span>—</span></div>`;
                }
            } else {
                tagsContainer.innerHTML = `<div class="meta-row"><strong>Colors:</strong> <span>—</span></div>`;
            }
        }

        // Replace viewer with correct content
        const viewer = buildAssetViewer(assetPath, mimeType);
        viewerContainer.innerHTML = "";
        viewerContainer.appendChild(viewer);

        modal.classList.remove("hidden");
    });

    document.querySelector(".caf-close").addEventListener("click", () => {
        document.getElementById("caf-asset-modal").classList.add("hidden");
    });



    function normalizeDateString(dateStr) {
        if (!dateStr) return null;

        // Fix malformed timestamps like 2025-11-03T06:40:34:192-0500 → 2025-11-03T06:40:34.192-0500
        const fixed = dateStr.replace(
            /^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}):(\d{3})([-+]\d{4})$/,
            "$1.$2$3"
        );

        const parsed = Date.parse(fixed);
        if (isNaN(parsed)) return null;
        return new Date(parsed);
    }


    function hideCommentsSection() {
        document.querySelectorAll(".comments-page").forEach(sec => {
            sec.style.display = "none";
            sec.classList.remove("active");
        });
    }




});

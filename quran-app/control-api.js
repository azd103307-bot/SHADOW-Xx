/* Bayerl local control API.
 * Deliberately limited to Quran playback and in-app navigation.
 * No device-file access, network credentials, eval, or arbitrary URL execution.
 */
(function () {
  "use strict";

  const ALLOWED_SECTIONS = new Set(["home", "reciters", "surahs", "library", "downloads"]);

  function text(value, maxLength) {
    if (typeof value !== "string") throw new Error("النص المطلوب غير صالح.");
    const result = value.trim();
    if (!result || result.length > maxLength) throw new Error("النص فارغ أو أطول من المسموح.");
    return result;
  }

  function currentSection() {
    const active = document.querySelector(".section.active");
    return active ? active.id : "home";
  }

  function getState() {
    return {
      version: 1,
      section: currentSection(),
      reciter: selected && selected.name ? selected.name : null,
      recitation: recitation && recitation.name ? recitation.name : null,
      playing: !!(audio && !audio.paused),
      hasAudio: !!(audio && audio.src)
    };
  }

  async function findAndSelectReciter(query) {
    const wanted = text(query, 100);
    if (!recitersLoaded || !reciters.length) {
      recitersLoaded = true;
      await loadReciters();
    }
    const normalized = normalizeReciterName(wanted);
    const exact = reciters
      .map((item, index) => ({ item, index }))
      .filter(entry => normalizeReciterName(entry.item.name) === normalized
        || normalizeReciterName(entry.item.name_latin) === normalized);

    let matches = exact;
    if (!matches.length) {
      matches = reciters
        .map((item, index) => ({ item, index }))
        .filter(entry => normalizeReciterName(entry.item.name).includes(normalized)
          || normalizeReciterName(entry.item.name_latin).includes(normalized));
    }
    if (!matches.length) throw new Error("لم يتم العثور على القارئ المطلوب.");
    if (matches.length > 1) throw new Error("اسم القارئ غير محدد؛ استخدم الاسم الكامل.");
    await chooseReciter(matches[0].index);
    return { ok: true, reciter: matches[0].item.name };
  }

  async function execute(command) {
    if (!command || typeof command !== "object" || Array.isArray(command)) {
      throw new Error("صيغة الأمر غير صحيحة.");
    }

    switch (command.action) {
      case "status":
        return { ok: true, state: getState() };

      case "section": {
        const section = text(command.section, 20);
        if (!ALLOWED_SECTIONS.has(section)) throw new Error("القسم المطلوب غير مسموح.");
        if (section === "surahs" && (!selected || !recitation)) {
          throw new Error("اختر قارئاً أولاً قبل فتح السور.");
        }
        showSection(section);
        return { ok: true, section };
      }

      case "searchReciters": {
        const query = text(command.query, 100);
        document.getElementById("reciterSearch").value = query;
        showSection("reciters");
        filterReciters();
        return { ok: true, query };
      }

      case "reciter":
        return await findAndSelectReciter(command.query);

      case "surah": {
        const number = Number(command.number);
        if (!Number.isInteger(number) || number < 1 || number > 114) {
          throw new Error("رقم السورة يجب أن يكون من 1 إلى 114.");
        }
        if (!selected || !recitation) throw new Error("اختر قارئاً أولاً.");
        const available = Array.isArray(recitation.surahs) ? recitation.surahs : [];
        if (available.length && !available.some(item => Number(item) === number
          || Number(item.number) === number)) {
          throw new Error("هذه السورة غير متاحة في الرواية المختارة.");
        }
        showSection("surahs");
        await playSurah(number);
        return { ok: true, surah: number, reciter: selected.name };
      }

      case "play":
        if (!audio || !audio.src) throw new Error("لا توجد تلاوة مختارة للتشغيل.");
        await audio.play();
        return { ok: true, playing: true };

      case "pause":
        if (!audio) throw new Error("مشغل الصوت غير متاح.");
        audio.pause();
        return { ok: true, playing: false };

      default:
        throw new Error("نوع الأمر غير مدعوم.");
    }
  }

  window.BayerlControl = Object.freeze({
    version: 1,
    getState,
    execute
  });
})();

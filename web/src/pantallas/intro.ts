const IDIOMAS: [string, string][] = [
  ['Català', 'Hola, món'],
  ['Español', 'Hola, mundo'],
  ['Euskara', 'Kaixo, mundua'],
  ['Galego', 'Ola, mundo'],
  ['Français', 'Bonjour, le monde'],
  ['Italiano', 'Ciao, mondo'],
  ['Português', 'Olá, mundo'],
  ['Deutsch', 'Hallo, Welt'],
  ['Nederlands', 'Hallo, wereld'],
  ['Svenska', 'Hej, världen'],
  ['Norsk', 'Hei, verden'],
  ['Suomi', 'Hei, maailma'],
  ['Polski', 'Witaj, świecie'],
  ['Čeština', 'Ahoj, světe'],
  ['Română', 'Salut, lume'],
  ['Magyar', 'Helló, világ'],
  ['Ελληνικά', 'Γεια σου, κόσμε'],
  ['Русский', 'Привет, мир'],
  ['Українська', 'Привіт, світе'],
  ['Türkçe', 'Merhaba, dünya'],
  ['العربية', 'مرحبا بالعالم'],
  ['עברית', 'שלום עולם'],
  ['हिन्दी', 'नमस्ते दुनिया'],
  ['中文', '你好，世界'],
  ['日本語', 'こんにちは世界'],
  ['한국어', '안녕하세요 세계'],
  ['Tiếng Việt', 'Xin chào thế giới'],
  ['Bahasa Indonesia', 'Halo, dunia'],
  ['Kiswahili', 'Habari, dunia'],
  ['Dansk', 'Hej, verden'],
];

export function mostrarIntro(contenedor: HTMLElement, alTerminar: () => void): void {
  const reducido = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  const lista = reducido ? IDIOMAS.slice(0, 1) : IDIOMAS;
  const T = reducido
    ? { hello: 800, idiomas: 1200, logoEntra: 400, logoQuieto: 500, logoSale: 700, fundido: 500 }
    : { hello: 1800, idiomas: 2800, logoEntra: 600, logoQuieto: 800, logoSale: 900, fundido: 700 };

  contenedor.innerHTML = `
    <div id="intro" role="presentation">
      <div class="saludo" id="intro-saludo" aria-live="polite">
        <p id="intro-texto">Hello World</p>
        <p class="intro-nombre">Cooking Code</p>
        <p id="intro-idioma"></p>
      </div>
      <div class="intro-logo" id="intro-logo" aria-label="JetBrains">
        <svg viewBox="0 0 100 100" role="img" aria-hidden="true">
          <defs>
            <linearGradient id="jb-g" x1="0" y1="0" x2="1" y2="1">
              <stop offset="0" stop-color="#ff8a1f"/>
              <stop offset=".5" stop-color="#ff318c"/>
              <stop offset="1" stop-color="#8b3dff"/>
            </linearGradient>
          </defs>
          <rect x="0" y="0" width="100" height="100" rx="12" fill="url(#jb-g)"/>
          <rect x="14" y="14" width="72" height="72" fill="#000"/>
          <text x="24" y="58" font-family="'JetBrains Mono', Arial, sans-serif" font-weight="700" font-size="30" fill="#fff">JB</text>
          <rect x="24" y="68" width="26" height="5" fill="#fff"/>
        </svg>
        <span>JetBrains</span>
      </div>
      <button type="button" id="saltar-intro">Saltar intro</button>
    </div>
  `;

  const intro = contenedor.querySelector<HTMLElement>('#intro')!;
  const saludo = contenedor.querySelector<HTMLElement>('#intro-saludo')!;
  const texto = contenedor.querySelector<HTMLElement>('#intro-texto')!;
  const idioma = contenedor.querySelector<HTMLElement>('#intro-idioma')!;
  const logo = contenedor.querySelector<HTMLElement>('#intro-logo')!;
  const btnSaltar = contenedor.querySelector<HTMLButtonElement>('#saltar-intro')!;

  const timers: number[] = [];
  const luego = (ms: number, fn: () => void) => {
    timers.push(window.setTimeout(fn, ms));
  };

  let terminado = false;
  const fundir = () => {
    if (terminado) return;
    terminado = true;
    timers.forEach((id) => window.clearTimeout(id));
    window.removeEventListener('keydown', onKey);
    saludo.classList.add('oculto');
    logo.classList.add('difuminado');
    intro.classList.add('fuera');
    window.setTimeout(() => {
      alTerminar();
    }, T.fundido);
  };

  const onKey = (e: KeyboardEvent) => {
    if (e.key === 'Escape' || e.key === 'Enter' || e.key === ' ') {
      e.preventDefault();
      fundir();
    }
  };

  btnSaltar.addEventListener('click', (e) => {
    e.stopPropagation();
    fundir();
  });
  intro.addEventListener('click', fundir);
  window.addEventListener('keydown', onKey);

  luego(T.hello, () => {
    const paso = T.idiomas / lista.length;
    lista.forEach(([nombre, frase], i) => {
      luego(paso * i, () => {
        texto.textContent = frase;
        idioma.textContent = nombre;
        texto.dir = /[\u0590-\u06ff]/.test(frase) ? 'rtl' : 'ltr';
      });
    });
    luego(T.idiomas, () => {
      saludo.classList.add('oculto');
      luego(250, () => {
        logo.classList.add('visible');
        luego(T.logoEntra + T.logoQuieto, () => {
          logo.classList.add('difuminado');
          luego(T.logoSale, fundir);
        });
      });
    });
  });
}

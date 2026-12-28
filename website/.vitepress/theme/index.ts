import '@fontsource/be-vietnam-pro/400.css'
import '@fontsource/be-vietnam-pro/500.css'
import '@fontsource/be-vietnam-pro/600.css'
import '@fontsource/be-vietnam-pro/700.css'
import 'katex/dist/katex.min.css'
import type { Theme } from 'vitepress'
import DefaultTheme from 'vitepress/theme-without-fonts'
import FlashCards from './components/FlashCards.vue'
import MermaidDiagram from './components/MermaidDiagram.vue'
import ProgressPage from './components/ProgressPage.vue'
import SiteLayout from './components/SiteLayout.vue'
import WeekView from './components/WeekView.vue'
import './style.css'

export default {
  extends: DefaultTheme,
  Layout: SiteLayout,
  enhanceApp({ app }) {
    app.component('FlashCards', FlashCards)
    app.component('MermaidDiagram', MermaidDiagram)
    app.component('ProgressPage', ProgressPage)
    app.component('WeekView', WeekView)
  },
} satisfies Theme

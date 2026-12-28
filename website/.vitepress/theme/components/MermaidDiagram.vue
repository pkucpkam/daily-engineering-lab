<script setup lang="ts">
import { useData } from 'vitepress'
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'

const props = defineProps<{ source: string }>()
const { isDark } = useData()
const host = ref<HTMLElement>()
const svg = ref('')
const hasFailed = ref(false)
const code = decodeURIComponent(props.source)
let observer: IntersectionObserver | undefined

async function draw() {
  try {
    const { default: mermaid } = await import('mermaid')
    mermaid.initialize({ startOnLoad: false, theme: isDark.value ? 'dark' : 'neutral', fontFamily: getComputedStyle(document.body).fontFamily })
    svg.value = (await mermaid.render(`mermaid-${crypto.randomUUID()}`, code)).svg
    hasFailed.value = false
  } catch { hasFailed.value = true }
}

// Chờ tới khi nhìn thấy mới vẽ: sơ đồ trong <details> đang đóng có kích thước 0 nên vẽ sớm sẽ hỏng.
onMounted(() => {
  observer = new IntersectionObserver(([entry]) => {
    if (!entry.isIntersecting) return
    observer!.disconnect()
    draw()
  }, { rootMargin: '300px' })
  observer.observe(host.value!)
})
onBeforeUnmount(() => observer?.disconnect())
watch(isDark, () => { if (svg.value) draw() })
</script>

<template>
  <div ref="host" class="diagram">
    <pre v-if="hasFailed"><code>{{ code }}</code></pre>
    <div v-else-if="svg" v-html="svg" />
    <p v-else class="muted">Đang vẽ sơ đồ…</p>
  </div>
</template>

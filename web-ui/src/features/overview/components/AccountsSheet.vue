<script setup lang="ts">
import { ref } from 'vue'

import { ru } from '@/shared/i18n/ru'
import BottomSheet from '@/shared/ui/BottomSheet.vue'
import SegmentedControl from '@/shared/ui/SegmentedControl.vue'

import OverviewPanel, { type OverviewView } from './OverviewPanel.vue'

defineProps<{ open: boolean }>()
const emit = defineEmits<{ close: [] }>()

const VIEWS: { value: OverviewView; label: string }[] = [
  { value: 'balances', label: ru.overview.view.balances },
  { value: 'payments', label: ru.overview.view.payments },
]

const view = ref<OverviewView>('balances')
</script>

<template>
  <BottomSheet :open="open" :title="ru.overview.title" @close="emit('close')">
    <div class="accounts" data-test="accounts-sheet">
      <SegmentedControl v-model="view" :options="VIEWS" :label="ru.overview.viewLabel" />
      <OverviewPanel :view="view" />
    </div>
  </BottomSheet>
</template>

<style scoped>
.accounts {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}
</style>

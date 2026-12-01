import { useAuditStore } from '@/features/audit/store/auditStore'
import { useChatStore } from '@/features/chat/store/chatStore'
import { useModelsStore } from '@/features/models/store/modelsStore'
import { useOverviewStore } from '@/features/overview/store/overviewStore'
import { usePaymentStore } from '@/features/payment/store/paymentStore'

/** Drops everything loaded for the signed-in client, so the next client never sees it. */
export function clearClientData(): void {
  useChatStore().reset()
  usePaymentStore().reset()
  useOverviewStore().reset()
  useAuditStore().reset()
  useModelsStore().reset()
}

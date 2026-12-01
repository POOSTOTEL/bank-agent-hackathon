const ACCOUNT_GROUP_SIZE = 4

/** Splits an IBAN into groups of four so that it can be read and wrapped on a narrow screen. */
export function formatAccount(account: string): string {
  const groups: string[] = []
  for (let start = 0; start < account.length; start += ACCOUNT_GROUP_SIZE) {
    groups.push(account.slice(start, start + ACCOUNT_GROUP_SIZE))
  }
  return groups.join(' ')
}

/** RFC 9457 ProblemDetail as admin-facade returns it (contracts/openapi/admin.yaml). */
export interface Problem {
  status: number
  code: string
  detail: string
}

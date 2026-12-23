import { Credentials, type AuthProps } from '@/ui/auth/Credentials'

export function Register(props: AuthProps) {
  return <Credentials mode="register" {...props} />
}

import { Credentials, type AuthProps } from '@/ui/auth/Credentials'

export function Login(props: AuthProps) {
  return <Credentials mode="login" {...props} />
}

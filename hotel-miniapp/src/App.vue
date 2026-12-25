<script setup lang="ts">
import { onShow } from '@dcloudio/uni-app'
import { useSession } from './stores/session'

const session = useSession()
onShow(() => { session.restore() })
</script>

<style>
page {
  background: #f6f5ef;
  color: #173e36;
  font-size: 28rpx;
}
</style>

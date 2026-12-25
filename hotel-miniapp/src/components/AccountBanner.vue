<template>
  <view class="banner">
    <image class="sky" src="/static/shanghai.svg" mode="scaleToFill" />
    <view class="brand">栖程酒店</view>
    <view class="subtitle">本地演示</view>
  </view>
</template>

<style scoped>
.banner { background: #123d36; height: 312rpx; position: relative; color: white; }
.banner .sky { position: absolute; width: 420rpx; height: 270rpx; right: 0; }
.banner .brand { position: relative; padding: 48rpx 40rpx 0; font: bold 53rpx/1.3 "Songti SC", "SimSun", serif; letter-spacing: 5rpx; }
.banner .subtitle { margin: 16rpx 40rpx; font-size: 26rpx; color: #f5d79e; letter-spacing: 4rpx; }
</style>

package com.drake.net.sample.ui.fragment.converter

import com.drake.net.Get
import com.drake.net.sample.R
import com.drake.net.sample.constants.Api
import com.drake.net.sample.converter.FastJsonConverter
import com.drake.net.sample.databinding.FragmentCustomConvertBinding
import com.drake.net.sample.model.GameModel
import com.drake.net.utils.scopeNetLife


class FastJsonConvertFragment :
    BaseConvertFragment<FragmentCustomConvertBinding>(R.layout.fragment_custom_convert) {

    override fun initView() {
        binding.tvConvertTip.text = """
            1. Fastjson2 的 Android 5 兼容版本
            2. 示例使用字段反序列化解析可变模型
        """.trimIndent()

        scopeNetLife {
            binding.tvFragment.text = Get<GameModel>(Api.GAME) {
                converter = FastJsonConverter() // 单例转换器, 此时会忽略全局转换器
            }.await().list[0].name
        }
    }

    override fun initData() {
    }

}

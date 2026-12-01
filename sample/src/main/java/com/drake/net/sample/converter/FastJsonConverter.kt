package com.drake.net.sample.converter

import com.alibaba.fastjson2.JSON
import com.alibaba.fastjson2.JSONReader
import com.drake.net.convert.JSONConvert
import org.json.JSONObject
import java.lang.reflect.Type

class FastJsonConverter : JSONConvert(code = "errorCode", message = "errorMsg", success = "0") {

    override fun <R> String.parseBody(succeed: Type): R? {
        val string = try {
            JSONObject(this).getString("data")
        } catch (e: Exception) {
            this
        }
        // Android 5 构件的构造器识别与 Kotlin 默认参数存在兼容问题，示例模型使用字段反序列化。
        return JSON.parseObject(string, succeed, JSONReader.Feature.FieldBased)
    }
}

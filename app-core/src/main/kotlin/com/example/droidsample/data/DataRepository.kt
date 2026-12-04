package com.example.droidsample.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Repository interface exposing an observable stream of string data items.
 */
interface DataRepository {
  val data: Flow<List<String>>
}

/**
 * Default [DataRepository] implementation emitting a static list containing `"Android"`.
 */
class DefaultDataRepository : DataRepository {
  override val data: Flow<List<String>> = flow { emit(listOf("Android")) }
}

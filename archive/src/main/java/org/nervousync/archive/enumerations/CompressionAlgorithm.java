/*
 * Licensed to the Nervousync Studio (NSYC) under one or more
 * contributor license agreements. See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.nervousync.archive.enumerations;

/**
 * <h2 class="en-US">Enumeration value of the archive compression algorithm</h2>
 * <h2 class="zh-CN">压缩算法枚举值</h2>
 *
 * @author Steven Wee	<a href="mailto:wmkm0113@gmail.com">wmkm0113@gmail.com</a>
 * @version $Revision: 1.0.0 $ $Date: Oct 26, 2026 09:37:28 $
 */
public enum CompressionAlgorithm {
	/**
	 * <span class="en-US">Store the payload without compression</span>
	 * <span class="zh-CN">原样存储条目数据</span>
	 */
	STORE,
	/**
	 * <span class="en-US">DEFLATE compression</span>
	 * <span class="zh-CN">DEFLATE 压缩</span>
	 */
	DEFLATE,
	/**
	 * <span class="en-US">Deflate64 compression</span>
	 * <span class="zh-CN">Deflate64 压缩</span>
	 */
	DEFLATE64,
	/**
	 * <span class="en-US">BZIP2</span>
	 * <span class="zh-CN">BZip2 压缩</span>
	 */
	BZIP2,
	/**
	 * <span class="en-US">LZMA1 compression</span>
	 * <span class="zh-CN">LZMA1 压缩</span>
	 */
	LZMA1,
	/**
	 * <span class="en-US">LZMA2 compression</span>
	 * <span class="zh-CN">LZMA2 压缩</span>
	 */
	LZMA2
}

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
 * <h2 class="en-US">Enumeration value of the archive compression framing</h2>
 * <h2 class="zh-CN">压缩架构枚举值</h2>
 *
 * @author Steven Wee	<a href="mailto:wmkm0113@gmail.com">wmkm0113@gmail.com</a>
 * @version $Revision: 1.0.0 $ $Date: Oct 26, 2026 09:37:28 $
 */
public enum CompressionFraming {
	/**
	 * <span class="en-US">Uncompressed byte stream</span>
	 * <span class="zh-CN">无外层压缩封装</span>
	 */
	RAW,
	/**
	 * <span class="en-US">Gzip</span>
	 * <span class="zh-CN">gzip 流封装</span>
	 */
	GZIP,
	/**
	 * <span class="en-US">BZIP2 stream</span>
	 * <span class="zh-CN">BZip2 流封装</span>
	 */
	BZIP2_STREAM,
	/**
	 * <span class="en-US">LZMA alone</span>
	 * <span class="zh-CN">独立 LZMA 流封装</span>
	 */
	LZMA_ALONE,
	/**
	 * <span class="en-US">XZ</span>
	 * <span class="zh-CN">XZ 流封装</span>
	 */
	XZ
}
